package android.view;

import android.os.Looper;

/** Compile-only stub for hidden framework BatchedInputEventReceiver; supplied at runtime by Android. */
public abstract class BatchedInputEventReceiver {
    public BatchedInputEventReceiver(InputChannel inputChannel, Looper looper, Choreographer choreographer) {
        throw new UnsupportedOperationException("Stub");
    }

    public void onInputEvent(InputEvent event) {
        throw new UnsupportedOperationException("Stub");
    }

    public final void finishInputEvent(InputEvent event, boolean handled) {
        throw new UnsupportedOperationException("Stub");
    }

    public void dispose() {
        throw new UnsupportedOperationException("Stub");
    }
}
