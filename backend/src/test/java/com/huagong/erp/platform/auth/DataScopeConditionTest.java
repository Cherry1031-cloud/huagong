package com.huagong.erp.platform.auth;

import com.huagong.erp.platform.auth.security.DataScopeCondition;
import com.huagong.erp.platform.auth.security.DataScopeType;
import com.huagong.erp.platform.auth.security.LoginUser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DataScopeConditionTest {

    private static LoginUser user(long id, Long deptId, DataScopeType scope, List<Long> customDeptIds) {
        return new LoginUser(id, "u" + id, List.of(), deptId, scope, customDeptIds, 1L);
    }

    @Test
    void allScopeAddsNoPredicate() {
        assertThat(DataScopeCondition.build(user(1, 100L, DataScopeType.ALL, List.of()),
                "dept_id", "owner_id", Set.of())).isEmpty();
    }

    @Test
    void deptScopeMatchesOwnDepartment() {
        assertThat(DataScopeCondition.build(user(1, 101L, DataScopeType.DEPT, List.of()),
                "dept_id", "owner_id", Set.of())).isEqualTo("dept_id = 101");
    }

    @Test
    void deptAndChildScopeUsesTheDescendantSet() {
        assertThat(DataScopeCondition.build(user(1, 100L, DataScopeType.DEPT_AND_CHILD, List.of()),
                "dept_id", "owner_id", Set.of(100L, 101L, 102L)))
                .isEqualTo("dept_id in (100, 101, 102)");
    }

    @Test
    void selfScopeMatchesOwner() {
        assertThat(DataScopeCondition.build(user(1002, 101L, DataScopeType.SELF, List.of()),
                "dept_id", "owner_id", Set.of())).isEqualTo("owner_id = 1002");
    }

    @Test
    void customScopeUsesTheConfiguredDepartments() {
        assertThat(DataScopeCondition.build(user(1, 100L, DataScopeType.CUSTOM, List.of(103L, 101L)),
                "dept_id", "owner_id", Set.of())).isEqualTo("dept_id in (101, 103)");
    }

    @Test
    void emptyCustomScopeMatchesNothing() {
        assertThat(DataScopeCondition.build(user(1, 100L, DataScopeType.CUSTOM, List.of()),
                "dept_id", "owner_id", Set.of())).isEqualTo("1 = 0");
    }

    @Test
    void rejectsInvalidColumnNames() {
        assertThatThrownBy(() -> DataScopeCondition.build(user(1, 100L, DataScopeType.DEPT, List.of()),
                "dept_id; drop table sys_user", "owner_id", Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
