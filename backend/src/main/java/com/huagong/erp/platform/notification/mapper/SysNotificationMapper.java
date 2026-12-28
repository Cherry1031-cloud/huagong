package com.huagong.erp.platform.notification.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.huagong.erp.platform.notification.entity.SysNotification;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SysNotificationMapper extends BaseMapper<SysNotification> {

    /**
     * Records a per-user read state for a shared notification. Executed through
     * MyBatis (not JdbcTemplate) so the session cache is cleared on update.
     */
    @Insert("INSERT IGNORE INTO sys_notification_read (id, tenant_id, notification_id, user_id, read_at) "
            + "VALUES (#{id}, #{tenantId}, #{notificationId}, #{userId}, NOW(3))")
    int insertSharedRead(@Param("id") Long id,
                         @Param("tenantId") Long tenantId,
                         @Param("notificationId") Long notificationId,
                         @Param("userId") Long userId);
}
