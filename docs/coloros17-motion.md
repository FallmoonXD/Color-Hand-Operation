# ColorOS 17 动效对照

参照设备是一加 PKR110。时长按系统动画倍率 1× 记录。组件的位置、材质和触摸归属由 CHO 管理。核对时分别检查透明度、缩放、位移和窗口移除。完整时长和肉眼可见的主要变化分别计量。

| CHO 组件 | ColorOS 实现或资源 | 使用的参数 |
| --- | --- | --- |
| 快速工具（默认） | SystemUI 单条音量窗弹簧 | 本机进入 700 ms、退出 500 ms。首次布局时开始淡入，同时准备玻璃材质。缩放中心跟随触发侧和手指高度 |
| 小组件、快速启动、任务切换器、虚拟触控板、放大镜、居中确认框，以及选用「原地浮现」的快速工具 | Settings 的 `coui_center_dialog_enter/exit` | 进入 250 ms，透明度 0→1、缩放 0.8→1，曲线 (0.3,0,0.1,1)。退出 150 ms，只淡出，曲线 (0.3,0,1,1)。入场被打断时从当前状态退出 |
| 键盘快捷方式、颜色和选择底部弹层 | `coui_bottom_dialog_enter/exit` | 上下平移各 250 ms，进入和退出分别使用上面的两条曲线。二级窗口先关，移除后再执行选项回调 |
| 首页更多、浮窗里的锚定菜单 | Settings 的 `DefaultScreenAnimationController`、`PopupMotionAnimateKitController`、`PopupGravityMotionParamsExtKt` | 透明度进入和退出的 response 分别为 0.27 / 0.23 秒，bounce 都为 0。缩放分别为 0.40/0.20 和 0.21/0（response/bounce）。两条弹簧独立结束。沿用 CHO 的锚点和避让规则 |
| 设置页面、工具编辑 Activity、预测返回 | `coui_{open,close}_slide_*`、框架 `BackProgressAnimator.onBackCancelled` | 四组页面转场均为 350 ms，透明度和位移各走对应插值。系统已经把取消的返回进度送回零，最后一帧直接归位 |
| 设置列表展开、应用快捷方式分组 | `ExpandableRecyclerConnector`、`COUIMoveEaseInterpolator`、AndroidX `RecyclerView.ItemAnimator` | 高度变化 400 ms，曲线 (0.3,0,0.1,1)。分组反向展开按剩余高度缩短时间。条目添加和移除的淡变为 120 ms。禁用触钮组直接显示禁用态 |
| 开关、滑条、单选、多选 | `COUISwitchParamsExtKt`、`StandardAnimationHandler`、`coui_btn_radio_*`、`coui_checkbox_*` 动画矢量 | 开关切换 0.4/0.3、回位 0.4/0.2。滑条轨道和滑块按压用各自弹簧。单选取消时填充 200 ms、圆点缩放 267 ms。多选填充 150 ms，勾线 300 ms，取消时填充延后 150 ms。[控件对照](coloros-controls.md) |
| 顶部渐变、短页及列表回弹 | `COUIPhysicalAnimationUtil`、`COUINestedScrollView`、`SpringOverScroller` | 标题和顶部遮罩随滚动位置更新。边缘按距离和视口计算阻尼，回弹按刷新间隔积分并合并不足半个像素的步进。范围内的滚动、惯性和焦点继续使用设备框架的 ScrollView/ListView |
| 音量按钮、边缘虚拟导航键 | SystemUI `VolumeAnimUtil`、`ScrimUtil` | 本机动画等级 1，进入 700 ms、退出 500 ms，弹簧为 0.7/0.2、0.7/0。等级大于 3 时使用 300 / 250 ms 和 0.9/0。等级读取不到时采用普通档 |
| 手势箭头 | SystemUI `BaseBezierCalculator.onGestureFinished` 的横向回位 | response 0.1 秒、bounce 0，从实际像素位移回到边缘。跟手和识别仍用触摸事件，箭头形状和抬高位置沿用 OHO+ |
| 屏幕自由移动 | SystemUI 单手模式的 `OneHandedDisplayAreaOrganizer` 和 `OneHandedInterpolator` | 平移复位读取系统资源，本机为 600 ms。没有位移时直接结束。映射点击前仍检查原前台窗口 |
| 原生材质首帧晚到 | SystemUI `CrossFadeHelper.fadeIn` 与 `Interpolators.ALPHA_IN` | 用 210 ms、曲线 (0.4,0,1,1) 从兜底画面过渡到原生材质。长按阈值、音量条空闲超时和模糊服务的首帧等待各自独立 |

第三方小组件内部、输入法、系统授权页和外部应用的转场由对应应用或系统绘制。对照覆盖 CHO 控制的动画属性，正常运行无需加载厂商 APK 的代码。

## 快速连续操作

0.5.3 保留上表的正常播放参数。页面、浮窗、弹窗、菜单和选择控件反向时，先承接上一帧实际绘制的位置和速度，再回到目标曲线。窗口改变缩放中心时同步换算位置和速度。衔接只作用于被打断的动画，时间上限为 40 ms，不延长原动画。系统动画倍率由 Android 应用一次。

已经显示的音量按钮沿用当前窗口。正在退场的同一音量窗口反向时，先移除原来的关闭回调。音量窗外的普通点击由前台应用接收一次。

快速工具和小组件在按下窗外时开始退出，并消费这次点击以保护下层页面。下一次打开仍要等旧面板退出，期间只保留最新一次请求。

以透明画面开始的工具在布局可用后即可开始动效。背景首帧到达时，已显示的实底按原有材质曲线切换到原生背景。完全不透明的入场保留原来的就绪等待与超时回退。

## 复测

使用 JDK 21 和仓库的 Gradle。下面的设备测试在已解锁的 PKR110、系统动画倍率 1×、已安装对应 CHO 的环境下执行。真实手势使用 LSPosed。独立测试进程不需要启用 CHO 的任何输入服务。

~~~powershell
.\gradlew.bat :app:assembleRelease :app:lintRelease :lsp:assembleDebug :lsp:lintDebug --offline
python -X utf8 tools/verify_native_motion.py --matrix --out verification/coui-installed
~~~

输出目录使用新名称。省略 --out 时只在临时目录生成测试文件。测试包使用单独的应用 ID，结束时核对自身 APK 哈希并卸载。系统设置、系统界面的动画类和资源只用于测试对照。CHO 的生产代码读取资源表，不把这些厂商组件打进 APK。

在覆盖升级之前，可以增加 --local 参数，让独立测试进程装载刚构建的发行包字节码。该模式仍从已安装的 CHO 读取资源，适用于资源表和材质文件兼容的开发包。--matrix 额外验证以下项目。

- 不同屏宽、夜间模式、字体倍率的设置页面，检查文字裁切、首帧遮挡、左右触钮方向图标和搜索清除按钮。
- 在测试应用的偏好文件里检查旧配置、备份限制和动作能力提示。
- 使用生成的硬件缓冲区检查背景映射、队列替换、窗口缩放和退出释放。真实的原生模糊服务还需在主包另测。
- 将合成的接触轨迹交给生产识别器和试划回传通道，检查长按、未达到门槛、取消、旧回调及拖动中状态刷新。该步骤不会向系统注册输入监听。

真实设备验收还要确认已加载模块与安装包一致，按下窗外时能退场，切换系统模糊后取景数能回到零，以及正常手势与试划隔离。完成后恢复原配置并息屏。安装包检查使用下列命令。

~~~powershell
python -X utf8 validation/lsp/apk_check.py --integrated
python -X utf8 validation/lsp/check_device_scope.py
~~~
