package com.servicehub.servicehubapi.util;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Utilitário de data/hora no fuso oficial da API (Horário de Brasília).
 */
public final class TimeUtils {

    public static final ZoneId SAO_PAULO_ZONE = ZoneId.of("America/Sao_Paulo");

    private TimeUtils() {
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(SAO_PAULO_ZONE).truncatedTo(ChronoUnit.SECONDS);
    }
}
