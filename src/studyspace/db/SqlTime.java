package studyspace.db;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
/** Fixed-width local date/time strings, second precision (C46). */
public final class SqlTime {
    private SqlTime() { }
    public static String format(LocalDateTime t) { return t.format(DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss", Locale.ROOT)); }
    public static LocalDateTime parse(String t) { return LocalDateTime.parse(t); }
}
