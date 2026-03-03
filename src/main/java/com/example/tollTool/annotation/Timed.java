package com.example.tollTool.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Annotation to mark methods for timing metrics
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Timed {
    
    /**
     * Name of the timer metric
     */
    String value() default "";
    
    /**
     * Description of the timer metric
     */
    String description() default "";
    
    /**
     * Additional tags for the metric
     */
    String[] tags() default {};
}