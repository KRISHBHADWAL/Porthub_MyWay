package dev.porthub.touch;

/**
 * Converts TouchEngine snapshots to changes for an SDL virtual joystick.
 * SDL's button numbers match the touch engine bits. Virtual triggers span
 * the entire signed range, unlike the normalized axes SDL gives a game.
 */
public abstract class SdlPad {
    private int held;
    private final short[] previous = {0, 0, 0, 0, Short.MIN_VALUE, Short.MIN_VALUE};

    protected abstract void button(int index, boolean down);
    protected abstract void axis(int index, short value);

    public void update(int buttons, float[] axes) {
        // Don't connect a virtual controller just because an idle overlay was shown or hidden.
        for (int changed = buttons ^ held; changed != 0; changed &= changed - 1) {
            int index = Integer.numberOfTrailingZeros(changed);
            button(index, (buttons & (1 << index)) != 0);
        }
        held = buttons;
        for (int i = 0; i < previous.length; ++i) {
            float v = i < 4 ? axes[i] : 2 * axes[i] - 1;
            short value = (short) Math.round(Math.max(-1f, Math.min(1f, v)) * (v < 0 ? 32768 : 32767));
            if (value == previous[i]) continue;
            axis(i, value);
            previous[i] = value;
        }
    }

    public void release() { update(0, new float[6]); }
}
