package io.github.dshelemonchak.markupresume.time;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Dates on the wire are what JavaScript's Date.toISOString() writes, milliseconds and all. */
public final class WireTime {

    public static final DateTimeFormatter ISO_MILLIS =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSXXX").withZone(ZoneOffset.UTC);

    private WireTime() {}
}
