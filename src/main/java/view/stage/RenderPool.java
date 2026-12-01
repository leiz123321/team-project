package view.stage;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * A fixed set of worker threads that share the bands of one pass of the
 * renderer. The calling thread takes part, the call returns when every band
 * is done, and a run allocates nothing, so it can be used many times a frame.
 * Bands are handed out one at a time, which balances uneven work.
 */
public final class RenderPool implements AutoCloseable {
    /** One pass of the renderer, cut into independent bands. */
    public interface Bands {
        /**
         * Does the work of one band. Bands run concurrently on different
         * threads and must not touch each other's pixels.
         *
         * @param band the band number, 0 to count - 1
         */
        void run(int band);
    }

    private final Thread[] workers;
    private final Object lock = new Object();
    private final AtomicInteger next = new AtomicInteger();
    private Bands task;
    private int count;
    private int generation;
    private int busy;
    private boolean closed;
    private Throwable failure;

    /**
     * Creates a pool.
     *
     * @param threads the number of threads that work on a pass, the calling
     *        thread included; 1 means no worker threads at all
     */
    public RenderPool(int threads) {
        this.workers = new Thread[Math.max(0, threads - 1)];
        for (int i = 0; i < this.workers.length; i++) {
            this.workers[i] = new Thread(this::work, "stage-render-" + (i + 1));
            this.workers[i].setDaemon(true);
            this.workers[i].start();
        }
    }

    /**
     * The number of threads that work on a pass, the calling thread included.
     *
     * @return the thread count
     */
    public int threads() {
        return this.workers.length + 1;
    }

    /**
     * Runs every band of a pass and returns when all are done.
     *
     * @param bands the number of bands
     * @param pass the work
     */
    public void run(int bands, Bands pass) {
        if (bands <= 0) {
            return;
        }
        if (this.workers.length == 0 || bands == 1) {
            for (int band = 0; band < bands; band++) {
                pass.run(band);
            }
            return;
        }
        synchronized (this.lock) {
            this.task = pass;
            this.count = bands;
            this.next.set(0);
            this.busy = this.workers.length;
            this.failure = null;
            this.generation++;
            this.lock.notifyAll();
        }
        Throwable mine = drain(pass, bands);
        Throwable theirs;
        boolean interrupted = false;
        synchronized (this.lock) {
            while (this.busy > 0) {
                try {
                    this.lock.wait();
                }
                catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            this.task = null;
            theirs = this.failure;
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        Throwable thrown = mine != null ? mine : theirs;
        if (thrown != null) {
            throw new IllegalStateException("a render band failed", thrown);
        }
    }

    private Throwable drain(Bands pass, int bands) {
        try {
            for (int band = this.next.getAndIncrement(); band < bands; band = this.next.getAndIncrement()) {
                pass.run(band);
            }
            return null;
        }
        catch (RuntimeException | Error e) {
            // Let the other threads run out of bands quickly.
            this.next.set(bands);
            return e;
        }
    }

    private void work() {
        int seen = 0;
        while (true) {
            Bands pass;
            int bands;
            synchronized (this.lock) {
                while (!this.closed && this.generation == seen) {
                    try {
                        this.lock.wait();
                    }
                    catch (InterruptedException e) {
                        return;
                    }
                }
                if (this.closed) {
                    return;
                }
                seen = this.generation;
                pass = this.task;
                bands = this.count;
            }
            Throwable thrown = drain(pass, bands);
            synchronized (this.lock) {
                if (thrown != null && this.failure == null) {
                    this.failure = thrown;
                }
                this.busy--;
                if (this.busy == 0) {
                    this.lock.notifyAll();
                }
            }
        }
    }

    /** Stops the worker threads. The pool must not be used afterwards. */
    @Override
    public void close() {
        synchronized (this.lock) {
            this.closed = true;
            this.lock.notifyAll();
        }
    }
}
