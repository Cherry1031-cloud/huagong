package com.huagong.erp.approval;

import java.util.List;

/** Resolves enabled users holding a role, used for countersign task fan-out. */
public interface RoleMemberClient {

    List<Long> members(String roleCode);
}
