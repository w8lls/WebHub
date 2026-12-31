package dev.svvagga.webhub.config.annoconfg.annotation.format;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

@Retention(RetentionPolicy.RUNTIME)
public @interface Config {
	enum Type {
		COMMON,
		CLIENT,
		SERVER
	}

	Type type();
	String path() default "";
}
