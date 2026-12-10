package ca.mcgill.ecse420.a3.Q3;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicIntegerArray;

/** Run directly with java; no external test library is required. */
public final class BoundedArrayQueueTest {
    private static final int TIMEOUT_SECONDS = 30;

    public static void main(String[] args) throws Exception {
        testWraparoundAndFifo();
        testBlockingAtEmptyAndFull();
        testConcurrentFifo();
        testMultipleProducersAndConsumers();
        System.out.println("All bounded queue tests passed.");
    }

    private static void testWraparoundAndFifo() throws Exception {
        BoundedArrayQueue<Integer> queue = new BoundedArrayQueue<>(2);
        queue.enqueue(1);
        queue.enqueue(2);
        check(queue.dequeue() == 1, "first item should be 1");
        queue.enqueue(3); // Reuses the array slot vacated by 1.
        check(queue.dequeue() == 2, "second item should be 2");
        check(queue.dequeue() == 3, "third item should be 3");

        try {
            new BoundedArrayQueue<>(0);
            throw new AssertionError("zero capacity should be rejected");
        } catch (IllegalArgumentException expected) {
            // A queue must have at least one slot.
        }
    }

    private static void testBlockingAtEmptyAndFull() throws Exception {
        BoundedArrayQueue<Integer> queue = new BoundedArrayQueue<>(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            CountDownLatch readerStarted = new CountDownLatch(1);
            Future<Integer> reader = pool.submit(() -> {
                readerStarted.countDown();
                return queue.dequeue();
            });
            check(readerStarted.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "reader did not start");
            expectBlocked(reader, "dequeue on an empty queue");
            queue.enqueue(1);
            check(reader.get(TIMEOUT_SECONDS, TimeUnit.SECONDS) == 1, "reader got the wrong item");

            queue.enqueue(2);
            CountDownLatch writerStarted = new CountDownLatch(1);
            Future<?> writer = pool.submit(() -> {
                writerStarted.countDown();
                queue.enqueue(3);
                return null;
            });
            check(writerStarted.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "writer did not start");
            expectBlocked(writer, "enqueue on a full queue");
            check(queue.dequeue() == 2, "full queue lost its first item");
            writer.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            check(queue.dequeue() == 3, "blocked writer did not insert its item");
        } finally {
            pool.shutdownNow();
        }
    }

    private static void testConcurrentFifo() throws Exception {
        final int count = 10_000;
        BoundedArrayQueue<Integer> queue = new BoundedArrayQueue<>(8);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> producer = pool.submit(() -> {
                for (int i = 0; i < count; i++) {
                    queue.enqueue(i);
                }
                return null;
            });
            Future<?> consumer = pool.submit(() -> {
                for (int i = 0; i < count; i++) {
                    check(queue.dequeue() == i, "FIFO order changed at " + i);
                }
                return null;
            });
            producer.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            consumer.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    private static void testMultipleProducersAndConsumers() throws Exception {
        final int producers = 4;
        final int consumers = 4;
        final int itemsPerProducer = 2_000;
        final int total = producers * itemsPerProducer;
        BoundedArrayQueue<Integer> queue = new BoundedArrayQueue<>(16);
        AtomicIntegerArray seen = new AtomicIntegerArray(total);
        ExecutorService pool = Executors.newFixedThreadPool(producers + consumers);
        List<Future<?>> tasks = new ArrayList<>();
        try {
            for (int p = 0; p < producers; p++) {
                final int producerId = p;
                tasks.add(pool.submit(() -> {
                    for (int i = 0; i < itemsPerProducer; i++) {
                        queue.enqueue(producerId * itemsPerProducer + i);
                    }
                    return null;
                }));
            }
            for (int c = 0; c < consumers; c++) {
                tasks.add(pool.submit(() -> {
                    for (int i = 0; i < total / consumers; i++) {
                        int item = queue.dequeue();
                        check(item >= 0 && item < total, "item out of range: " + item);
                        check(seen.incrementAndGet(item) == 1, "duplicate item: " + item);
                    }
                    return null;
                }));
            }
            for (Future<?> task : tasks) {
                task.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            }
            for (int i = 0; i < total; i++) {
                check(seen.get(i) == 1, "missing item: " + i);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static void expectBlocked(Future<?> future, String operation) throws Exception {
        try {
            future.get(200, TimeUnit.MILLISECONDS);
            throw new AssertionError(operation + " should wait");
        } catch (TimeoutException expected) {
            // The operation did not complete while the queue was empty or full.
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
