package com.huagong.erp.approval;

import java.util.List;
import java.util.Map;

/** Resolves user ids to display names for approval views. */
public interface UserDirectoryClient {

    Map<String, String> names(List<Long> userIds);
}
