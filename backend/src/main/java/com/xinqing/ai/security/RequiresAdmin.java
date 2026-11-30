package com.xinqing.ai.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法/控制器级管理员权限声明注解（与 URL 前缀构成纵深防御）：
 * 即使未来控制器路由调整未挂在 /api/admin 下，TokenInterceptor 仍会强制校验 ADMIN 角色。
 */
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequiresAdmin {}
