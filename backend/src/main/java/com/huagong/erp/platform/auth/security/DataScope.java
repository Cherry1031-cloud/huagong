package com.huagong.erp.platform.auth.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a mapper select method whose SQL should be filtered by the current
 * user's data scope. Column names are developer-controlled aliases.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DataScope {

    String deptColumn() default "dept_id";

    String ownerColumn() default "owner_id";
}
