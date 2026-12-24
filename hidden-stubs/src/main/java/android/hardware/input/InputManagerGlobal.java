package android.hardware.input;

import android.view.InputMonitor;

/** Compile-only stub for hidden framework InputManagerGlobal; supplied at runtime by Android. */
public final class InputManagerGlobal {
    private InputManagerGlobal() {}

    public static InputManagerGlobal getInstance() {
        throw new UnsupportedOperationException("Stub");
    }

    public InputMonitor monitorGestureInput(String name, int displayId) {
        throw new UnsupportedOperationException("Stub");
    }
}
