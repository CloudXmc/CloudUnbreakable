package com.cloudxmc.unbreakable.manager;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ReloadManagerTest {
    // 测试队列仅在测试线程消费，不跨线程共享，也不进入成品 JAR。
    private final List<Runnable> work = new ArrayList<>();
    private final List<Runnable> replies = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();
    private final List<Exception> errors = new ArrayList<>();

    @Test void submissionExceptionDoesNotPermanentlyLatchBusyState() {
        var attempts = new AtomicInteger();
        var manager = new ReloadManager(() -> true, action -> {
            if (attempts.getAndIncrement() == 0) {
                throw new IllegalStateException("scheduler rejected");
            }
            work.add(action);
            return true;
        }, (sender, action) -> replies.add(action), (sender, key) -> messages.add(key), errors::add);
        manager.reload(null);
        manager.reload(null);
        assertEquals(List.of("reload-failed"), messages);
        assertEquals(1, errors.size());
        assertEquals(1, work.size());
        work.removeFirst().run();
        replies.removeFirst().run();
        assertEquals(List.of("reload-failed", "reloaded"), messages);
    }

    @Test void rejectedSubmissionAlsoReleasesBusyState() {
        var attempts = new AtomicInteger();
        var manager = new ReloadManager(() -> true, action -> {
            if (attempts.getAndIncrement() == 0) {
                return false;
            }
            work.add(action);
            return true;
        }, (sender, action) -> replies.add(action), (sender, key) -> messages.add(key), errors::add);
        manager.reload(null);
        manager.reload(null);
        assertEquals(List.of("reload-failed"), messages);
        assertEquals(1, work.size());
    }

    @Test void overlappingRequestsDoNotCreateParallelConfigurationReads() {
        var reads = new AtomicInteger();
        var manager = new ReloadManager(() -> { reads.incrementAndGet(); return true; }, action -> {
            work.add(action); return true;
        }, (sender, action) -> replies.add(action), (sender, key) -> messages.add(key), errors::add);
        manager.reload(null);
        manager.reload(null);
        assertEquals(0, reads.get());
        assertEquals(1, work.size());
        assertEquals(List.of("reload-busy"), messages);
        work.removeFirst().run();
        assertEquals(1, reads.get());
        assertEquals(List.of("reload-busy"), messages); // 异步完成不直接访问发送者。
        replies.removeFirst().run();
        assertEquals(List.of("reload-busy", "reloaded"), messages);
    }

    @Test void simultaneousRegionRequestsSubmitOnlyOneReloadTask() throws Exception {
        var scheduled = new ConcurrentLinkedQueue<Runnable>();
        var responses = new ConcurrentLinkedQueue<String>();
        var reads = new AtomicInteger();
        var manager = new ReloadManager(() -> { reads.incrementAndGet(); return true; }, action -> {
            scheduled.add(action); return true;
        }, (sender, action) -> action.run(), (sender, key) -> responses.add(key), failure -> fail(failure));
        var start = new CountDownLatch(1);
        // 等待仅存在于测试线程，插件生产 Region 回调不使用 get/await。
        try (var workers = Executors.newFixedThreadPool(8)) {
            var futures = new ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 8; i++) {
                futures.add(workers.submit(() -> {
                    try {
                        if (!start.await(5, TimeUnit.SECONDS)) { throw new AssertionError("timeout"); }
                        manager.reload(null);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(interrupted);
                    }
                }));
            }
            start.countDown();
            for (var future : futures) { future.get(5, TimeUnit.SECONDS); }
        }
        assertEquals(1, scheduled.size());
        assertEquals(7, responses.stream().filter("reload-busy"::equals).count());
        scheduled.remove().run();
        assertEquals(1, reads.get());
        assertEquals(1, responses.stream().filter("reloaded"::equals).count());
    }

    @Test void readFailureAllowsNextReloadAndRoutesFailureReply() {
        var reads = new AtomicInteger();
        var manager = new ReloadManager(() -> {
            if (reads.getAndIncrement() == 0) { throw new IOException("bad file"); }
            return true;
        }, action -> { work.add(action); return true; },
                (sender, action) -> replies.add(action), (sender, key) -> messages.add(key), errors::add);
        manager.reload(null);
        work.removeFirst().run();
        assertTrue(messages.isEmpty());
        replies.removeFirst().run();
        manager.reload(null);
        work.removeFirst().run();
        replies.removeFirst().run();
        assertEquals(List.of("reload-failed", "reloaded"), messages);
        assertEquals(1, errors.size());
    }

    @Test void disableBeforeAsyncExecutionSuppressesReadsAndReplies() {
        var reads = new AtomicInteger();
        var manager = new ReloadManager(() -> { reads.incrementAndGet(); return true; }, action -> {
            work.add(action); return true;
        }, (sender, action) -> replies.add(action), (sender, key) -> messages.add(key), errors::add);
        manager.reload(null);
        manager.close();
        work.removeFirst().run();
        manager.reload(null);
        assertEquals(0, reads.get());
        assertTrue(work.isEmpty());
        assertTrue(replies.isEmpty());
        assertTrue(messages.isEmpty());
    }

    @Test void disableAfterAsyncCompletionSuppressesAlreadyQueuedReply() {
        var manager = new ReloadManager(() -> true, action -> { work.add(action); return true; },
                (sender, action) -> replies.add(action), (sender, key) -> messages.add(key), errors::add);
        manager.reload(null);
        work.removeFirst().run();
        manager.close();
        replies.removeFirst().run();
        assertTrue(messages.isEmpty());
    }
}
