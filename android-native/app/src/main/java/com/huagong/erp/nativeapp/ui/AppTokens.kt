package com.huagong.erp.nativeapp.ui

import androidx.compose.ui.unit.dp

/**
 * 全 App 统一的间距 token。
 *
 * 约定：
 * - 只用于外边距、内边距、组件间距、容器尺寸；
 * - 以 4dp 为基准，不要在这里塞字号/颜色；
 * - 页面里不要再写 10/14/18/22/50dp 这类“随手值”。
 */
object AppSpacing {
    /** 4dp，最小的视觉间距。 */
    val xs = 4.dp

    /** 8dp，紧凑元素之间。 */
    val sm = 8.dp

    /** 12dp，常规内容间距。 */
    val md = 12.dp

    /** 16dp，页面左右边距 / 卡片内边距。 */
    val lg = 16.dp

    /** 24dp，区块之间。 */
    val xl = 24.dp

    /** 32dp，大区块/页面留白。 */
    val xxl = 32.dp

    /** 48dp，登录页等大留白。 */
    val xxxl = 48.dp

    /** 页面统一左右边距。 */
    val screen = lg

    /** 卡片统一内边距。 */
    val card = lg

    /** 区块标题与内容之间。 */
    val section = xl
}

/**
 * 圆角 token。
 *
 * 大卡片用大圆角，小控件用小圆角；不要全 App 一个 16dp。
 */
object AppRadius {
    /** 4dp，标签/极小控件。 */
    val xs = 4.dp

    /** 8dp，小按钮、输入框内元素。 */
    val sm = 8.dp

    /** 12dp，常规输入框/小卡片。 */
    val md = 12.dp

    /** 16dp，大卡片。 */
    val lg = 16.dp

    /** 24dp，底部弹窗/大容器。 */
    val xl = 24.dp

    /** 28dp，底部 Sheet 顶部。 */
    val sheet = 28.dp
}

/**
 * 尺寸 token。
 *
 * 注意：图标 20/24dp、触控 48dp、分割线 1dp、边框 0.5dp 是 Material 规范，
 * 不属于 4dp 间距栅格，单独放这里。
 */
object AppSizes {
    /** 0.5dp 描边，用于卡片/分割。 */
    val hairline = 0.5.dp

    /** 1dp 分割线。 */
    val divider = 1.dp

    /** 最小触控区域。 */
    val touchTarget = 48.dp

    /** 登录/主操作按钮高度。 */
    val buttonHeight = 52.dp

    /** 小图标。 */
    val iconSm = 20.dp

    /** 标准图标。 */
    val iconMd = 24.dp

    /** 空状态/错误状态图标。 */
    val iconLg = 32.dp

    /** 小图标容器（设置行）。 */
    val iconContainerSm = 40.dp

    /** 工作台图标容器。 */
    val iconContainer = 44.dp

    /** 底部选择列表的高度。 */
    val listPickerHeight = 160.dp

    /** 细进度圈线宽。 */
    val progressStroke = 2.dp

    /** 页面加载进度圈线宽。 */
    val progressStrokeLarge = 3.dp

    /** “我的”页头像尺寸。 */
    val avatarLg = 52.dp
}
