package ca.mcgill.ecse420.a3.Q3;

import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;

/**
 * A bounded FIFO queue backed by a circular array
 * Producers only acquire the tail lock and consumers only acquire the head lock
 * so that they can work at the same time when the queue is neither empty or full
 */
public final class BoundedArrayQueue <T> {

    // Initilizations
    private final Object[] array;
    private final Semaphore freeSlots;
    private final Semaphore availableItems;
    private final ReentrantLock headLock = new ReentrantLock();
    private final ReentrantLock tailLock = new ReentrantLock();

    // Each index is accessed only while holding its corresponding lock
    private int head;
    private int tail;

    public BoundedArrayQueue(int capacity) {

        if (capacity <= 0) { // Denies arrays of length 0
            throw new IllegalArgumentException("capacity must be positive");
        }

        array = new Object[capacity]; // Initializes the array
        freeSlots = new Semaphore(capacity, true); // All slots start as free
        availableItems = new Semaphore(0, true); // Empty so no items
    }

    // Waits for space, then inserts an item at the tail
    public void enqueue(T item) throws InterruptedException {

        Objects.requireNonNull(item, "item"); // Rejects null items
        freeSlots.acquire(); // Waits untill there is space
        tailLock.lock(); // Grabs the tail lock

        try {
            array[tail] = item; // Writes into the array at the tail
            tail = nextIndex(tail); // Advances tail
            availableItems.release(); // Releases the permit
        } finally {
            tailLock.unlock(); // Release the lock even if the operation fails
        }
    }

    // Waits for an item, then removes and returns the oldest one
    @SuppressWarnings("unchecked")
    public T dequeue() throws InterruptedException {

        availableItems.acquire(); // Waits until an item exists
        headLock.lock(); // Grabs the lock

        try {
            T item = (T) array[head]; // Grabs the item at the head
            array[head] = null; // Clears the references after removal
            head = nextIndex(head); // Increments head index
            freeSlots.release(); // Releases the slot permit
            return item;
        } finally {
            headLock.unlock(); // Release the lock even if the operation fails
        }
    }

    private int nextIndex(int index) { // Defines the wrap around to ensure a circular queue

        return index + 1 == array.length ? 0 : index + 1;

    }
}
