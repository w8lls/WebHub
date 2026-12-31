/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.utilities;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

public abstract class Log {
    private static final Logger logger = LogUtils.getLogger();

    /**
     * beta-20 HARDENING: the logging methods used to throw for pages
     * containing '%' (URLs like ".../search?q=test%3Fpage%3D2" were passed
     * straight into String.format). An uncaught UnknownFormatConversion-
     * Exception on the render thread KILLED THE GAME - this was the
     * "other player randomly crashes" bug. Formatting may now never throw.
     */
    private static String fmt(String what, Object[] data) {
        try {
            return (data == null || data.length == 0) ? what : String.format(what, data);
        } catch (Throwable t) {
            // bad format string / bad args: log the raw text instead
            StringBuilder sb = new StringBuilder(what);
            if (data != null) {
                for (Object o : data) {
                    sb.append(" {").append(o).append('}');
                }
            }
            return sb.toString();
        }
    }

    public static void info(String what, Object... data) {
        logger.info(fmt(what, data));
    }

    public static void warning(String what, Object... data) {
        logger.warn(fmt(what, data));
    }

    public static void error(String what, Object... data) {
        logger.error(fmt(what, data));
    }

    public static void infoEx(String what, Throwable e, Object... data) {
        logger.info(fmt(what, data), e);
    }

    public static void warningEx(String what, Throwable e, Object... data) {
        logger.warn(fmt(what, data), e);
    }

    public static void errorEx(String what, Throwable e, Object... data) {
        logger.error(fmt(what, data), e);
    }
}
