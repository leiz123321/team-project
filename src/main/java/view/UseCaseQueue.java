package view;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Where the screens send their calls to the controllers. The calls sent to
 * one queue run one after another, in the order they were sent, on that
 * queue's own worker thread. Reading a file or waiting for the language
 * model leaves the event thread free to paint.
 *
 * <p>The game runs with two queues. The game screen has one to itself, so
 * two use cases of the game never run at the same moment, which the game's
 * core relies on. The other screens share the second, so they are answered
 * while the opponent's use case waits for the language model. A use case of
 * one queue may therefore run at the same moment as a use case of the other;
 * the game and settings screens share the opponent profile store.
 *
 * <p>The answers arrive through the view models on a worker thread; a
 * screen moves them to the Swing event thread before it touches anything it
 * paints (see {@link view.ui.Screen#runOnEventThread}).
 */
public final class UseCaseQueue {
    private static final String THREAD_NAME = "vanitas-use-cases";

    private final Executor executor;

    private UseCaseQueue(Executor executor) {
        this.executor = executor;
    }

    /**
     * Creates a queue of the kind the game runs with: it has one worker
     * thread, which does not keep the program alive when the window closes.
     *
     * @return a new queue with its own thread
     */
    public static UseCaseQueue background() {
        ThreadFactory factory = task -> {
            Thread thread = new Thread(task, THREAD_NAME);
            thread.setDaemon(true);
            return thread;
        };
        return new UseCaseQueue(Executors.newSingleThreadExecutor(factory));
    }

    /**
     * Creates a queue that runs every call at once, on the thread that sends
     * it. Tools and tests use it, so that the answer is there when the call
     * returns.
     *
     * @return a new queue without a thread
     */
    public static UseCaseQueue immediate() {
        return new UseCaseQueue(Runnable::run);
    }

    /**
     * Sends a call to a controller.
     *
     * @param call the call; it runs after every call sent before it
     */
    public void submit(Runnable call) {
        this.executor.execute(call);
    }
}
