package com.B0cka.ege.aspect;

import com.B0cka.ege.enums.AppEventType;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface TrackEvent {

    AppEventType value();

    String gradeParam() default "";

    String subjectParam() default "";
}