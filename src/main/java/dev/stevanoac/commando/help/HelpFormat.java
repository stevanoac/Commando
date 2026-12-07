package dev.stevanoac.commando.help;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Encapsulates the visual format and layout of paginated help menus.
 */
public class HelpFormat {

    private final List<String> headerLines;
    private final String entryFormat;
    private final List<String> footerLines;
    private final List<String> lastPageFooterLines;
    private final List<String> emptyMessageLines;

    public HelpFormat(String header, String entry, String footer) {
        this(splitLines(header), entry, splitLines(footer), null, Collections.singletonList("&eNo commands available for /%command%."));
    }

    public HelpFormat(String header, String entry, String footer, String emptyMessage) {
        this(splitLines(header), entry, splitLines(footer), null, splitLines(emptyMessage));
    }

    public HelpFormat(List<String> headerLines, String entryFormat, List<String> footerLines) {
        this(headerLines, entryFormat, footerLines, null, Collections.singletonList("&eNo commands available for /%command%."));
    }

    public HelpFormat(List<String> headerLines, String entryFormat, List<String> footerLines, List<String> emptyMessageLines) {
        this(headerLines, entryFormat, footerLines, null, emptyMessageLines);
    }

    public HelpFormat(List<String> headerLines,
                      String entryFormat,
                      List<String> footerLines,
                      List<String> lastPageFooterLines,
                      List<String> emptyMessageLines) {
        this.headerLines = (headerLines != null) ? Collections.unmodifiableList(new ArrayList<>(headerLines)) : Collections.emptyList();
        this.entryFormat = (entryFormat != null) ? entryFormat : "&6/%syntax% &7- %description%";
        this.footerLines = (footerLines != null) ? Collections.unmodifiableList(new ArrayList<>(footerLines)) : Collections.emptyList();
        this.lastPageFooterLines = (lastPageFooterLines != null) ? Collections.unmodifiableList(new ArrayList<>(lastPageFooterLines)) : null;
        this.emptyMessageLines = (emptyMessageLines != null) ? Collections.unmodifiableList(new ArrayList<>(emptyMessageLines)) : Collections.emptyList();
    }

    /**
     * Creates a {@link HelpFormat} representing the default Commando help menu.
     *
     * @return the default format
     */
    public static HelpFormat defaultFormat() {
        return builder()
                .header("&e=== &6%COMMAND% Help (%page%/%maxPages%) &e===")
                .entry("&6/%syntax% &7- %description%")
                .footer("&eUse &6/%command% help %nextPage% &efor more.")
                .lastPageFooter("&eUse &6/%command% help <page> &efor more.")
                .emptyMessage("&eNo commands available for /%command%.")
                .build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder()
                .header(this.headerLines)
                .entry(this.entryFormat)
                .footer(this.footerLines)
                .lastPageFooter(this.lastPageFooterLines)
                .emptyMessage(this.emptyMessageLines);
    }

    public List<String> getHeaderLines() {
        return headerLines;
    }

    public String getEntryFormat() {
        return entryFormat;
    }

    public List<String> getFooterLines() {
        return footerLines;
    }

    public List<String> getLastPageFooterLines() {
        return lastPageFooterLines;
    }

    public List<String> getEmptyMessageLines() {
        return emptyMessageLines;
    }

    private static List<String> splitLines(String text) {
        if (text == null) {
            return Collections.emptyList();
        }
        return Arrays.asList(text.split("\\r?\\n"));
    }

    /**
     * Builder for configuring {@link HelpFormat}.
     */
    public static class Builder {
        private List<String> headerLines = new ArrayList<>();
        private String entryFormat = "&6/%syntax% &7- %description%";
        private List<String> footerLines = new ArrayList<>();
        private List<String> lastPageFooterLines = null;
        private List<String> emptyMessageLines = Collections.singletonList("&eNo commands available for /%command%.");

        public Builder header(String... lines) {
            this.headerLines = splitAndAdd(lines);
            return this;
        }

        public Builder header(List<String> lines) {
            this.headerLines = (lines != null) ? new ArrayList<>(lines) : new ArrayList<String>();
            return this;
        }

        public Builder entry(String entryFormat) {
            this.entryFormat = entryFormat;
            return this;
        }

        public Builder footer(String... lines) {
            this.footerLines = splitAndAdd(lines);
            return this;
        }

        public Builder footer(List<String> lines) {
            this.footerLines = (lines != null) ? new ArrayList<>(lines) : new ArrayList<String>();
            return this;
        }

        public Builder lastPageFooter(String... lines) {
            this.lastPageFooterLines = splitAndAdd(lines);
            return this;
        }

        public Builder lastPageFooter(List<String> lines) {
            this.lastPageFooterLines = (lines != null) ? new ArrayList<>(lines) : null;
            return this;
        }

        public Builder emptyMessage(String... lines) {
            this.emptyMessageLines = splitAndAdd(lines);
            return this;
        }

        public Builder emptyMessage(List<String> lines) {
            this.emptyMessageLines = (lines != null) ? new ArrayList<>(lines) : new ArrayList<String>();
            return this;
        }

        public HelpFormat build() {
            return new HelpFormat(headerLines, entryFormat, footerLines, lastPageFooterLines, emptyMessageLines);
        }

        private static List<String> splitAndAdd(String... lines) {
            if (lines == null || lines.length == 0) {
                return new ArrayList<>();
            }
            List<String> list = new ArrayList<>();
            for (String line : lines) {
                if (line != null) {
                    list.addAll(Arrays.asList(line.split("\\r?\\n")));
                }
            }
            return list;
        }
    }
}
