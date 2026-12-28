package port263;

import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.Component;

public final class LegacyCycle<T> {
    private final Function<T, Component> display;
    private Collection<T> values = List.of();
    private T initial;
    private boolean onlyValue;

    private LegacyCycle(Function<T, Component> display) { this.display = display; }

    public static <T> LegacyCycle<T> builder(Function<T, Component> display) { return new LegacyCycle<>(display); }

    public LegacyCycle<T> withValues(Collection<T> values) { this.values = List.copyOf(values); return this; }

    @SafeVarargs
    public final LegacyCycle<T> withValues(T... values) { return withValues(List.of(values)); }

    public LegacyCycle<T> withInitialValue(T value) { initial = value; return this; }

    public LegacyCycle<T> displayOnlyValue() { onlyValue = true; return this; }

    public CycleButton<T> create(int x, int y, int width, int height, Component narration,
                                 CycleButton.OnValueChange<T> change) {
        T selected = values.contains(initial) ? initial : values.iterator().next();
        var builder = CycleButton.builder(display, selected).withValues(values);
        if (onlyValue) builder.displayOnlyValue();
        return builder.create(x, y, width, height, narration, change);
    }
}
