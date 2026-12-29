package dev.stevanoac.commando.adapter;

import org.bukkit.command.CommandSender;

import java.util.Collections;
import java.util.List;

/**
 * Built-in adapter for decimal number arguments.
 */
public class DoubleAdapter implements ArgumentAdapter<Double> {

    @Override
    public Double parse(CommandSender sender, String input) throws IllegalArgumentException {
        try {
            double value = Double.parseDouble(input);
            // NaN and Infinity slip through range checks such as "amount <= 0"
            if (Double.isFinite(value)) {
                return value;
            }
        } catch (NumberFormatException ignored) {}
        throw new IllegalArgumentException("'" + input + "' is not a valid decimal number.");
    }

    @Override
    public List<String> suggest(CommandSender sender, String currentInput) {
        return Collections.emptyList();
    }
}
