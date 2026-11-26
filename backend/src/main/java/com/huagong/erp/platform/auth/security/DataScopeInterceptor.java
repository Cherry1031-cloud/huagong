package com.huagong.erp.platform.auth.security;

import com.huagong.erp.platform.dept.service.DeptScopeService;
import lombok.RequiredArgsConstructor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.sql.Connection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Appends the current user's data scope to mapper selects annotated with
 * {@link DataScope}. Intended for simple single-table selects; complex joins
 * should build the predicate explicitly.
 */
@Component
@RequiredArgsConstructor
@Intercepts(@Signature(type = StatementHandler.class, method = "prepare",
        args = {Connection.class, Integer.class}))
public class DataScopeInterceptor implements Interceptor {

    private static final String MARKER = "/* data-scope */";
    private static final List<String> STOP_WORDS = List.of(" order by ", " limit ", " group by ", " having ");

    /**
     * Resolved lazily: the interceptor is created while the SqlSessionFactory
     * is being built, so it must not depend on mappers eagerly.
     */
    private final ObjectProvider<DeptScopeService> deptScopeServiceProvider;
    private final Map<String, Optional<DataScope>> annotationCache = new ConcurrentHashMap<>();

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        StatementHandler handler = (StatementHandler) invocation.getTarget();
        MetaObject meta = SystemMetaObject.forObject(handler);
        if (!meta.hasGetter("delegate.mappedStatement")) {
            return invocation.proceed();
        }

        MappedStatement statement = (MappedStatement) meta.getValue("delegate.mappedStatement");
        DataScope dataScope = findAnnotation(statement.getId());
        if (dataScope == null) {
            return invocation.proceed();
        }

        LoginUser user = CurrentUser.get();
        if (user != null && user.dataScope() == DataScopeType.ALL) {
            return invocation.proceed();
        }

        BoundSql boundSql = handler.getBoundSql();
        String sql = boundSql.getSql();
        if (sql == null || !sql.trim().toLowerCase(Locale.ROOT).startsWith("select") || sql.contains(MARKER)) {
            return invocation.proceed();
        }

        Set<Long> descendantDeptIds = user != null && user.dataScope() == DataScopeType.DEPT_AND_CHILD
                ? deptScopeServiceProvider.getObject().descendantIds(user.deptId())
                : Set.of();
        String condition = DataScopeCondition.build(
                user, dataScope.deptColumn(), dataScope.ownerColumn(), descendantDeptIds);
        if (condition.isBlank()) {
            return invocation.proceed();
        }

        MetaObject boundSqlMeta = SystemMetaObject.forObject(boundSql);
        boundSqlMeta.setValue("sql", inject(sql, condition));
        return invocation.proceed();
    }

    private DataScope findAnnotation(String statementId) {
        return annotationCache.computeIfAbsent(statementId, id -> {
            int lastDot = id.lastIndexOf('.');
            if (lastDot < 0) {
                return Optional.empty();
            }
            String className = id.substring(0, lastDot);
            String methodName = id.substring(lastDot + 1);
            try {
                Class<?> type = Class.forName(className);
                for (Method method : type.getMethods()) {
                    if (method.getName().equals(methodName)) {
                        DataScope annotation = method.getAnnotation(DataScope.class);
                        if (annotation != null) {
                            return Optional.of(annotation);
                        }
                    }
                }
            } catch (ClassNotFoundException ignored) {
                // not a mapper interface
            }
            return Optional.empty();
        }).orElse(null);
    }

    private String inject(String sql, String condition) {
        String lower = sql.toLowerCase(Locale.ROOT);
        int insertAt = sql.length();
        for (String stopWord : STOP_WORDS) {
            int index = lower.lastIndexOf(stopWord);
            if (index >= 0 && index < insertAt) {
                insertAt = index;
            }
        }

        String head = sql.substring(0, insertAt);
        String tail = sql.substring(insertAt);
        if (lower.contains(" where ")) {
            return head + " " + MARKER + " and (" + condition + ")" + tail;
        }
        return head + " " + MARKER + " where (" + condition + ")" + tail;
    }
}
