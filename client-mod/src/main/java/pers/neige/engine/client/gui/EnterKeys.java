package pers.neige.engine.client.gui;

/** A single gesture lasts until both Enter keys are up, including across changes of input focus. */
final class EnterKeys {
    private boolean main;
    private boolean keypad;

    boolean press(boolean numberPad) {
        boolean first = !main && !keypad;
        if (numberPad) keypad = true;
        else main = true;
        return first;
    }

    void release(boolean numberPad) {
        if (numberPad) keypad = false;
        else main = false;
    }

    void sync(boolean mainDown, boolean keypadDown) {
        main = mainDown;
        keypad = keypadDown;
    }
}
