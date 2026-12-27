# 许可与来源

除另有标注外，本仓库的原创源码适用 [Mozilla Public License 2.0](LICENSE)。改编文件沿用各自的上游许可和署名。 [完整的第三方许可与署名](app/src/main/resources/META-INF/notices/THIRD_PARTY_NOTICES.md)

> This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0. If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.

## 项目来源

本项目基于 qttkx213 的 [WeType-COUI（微键）](https://github.com/qttkx213/WeType-COUI)，上游基线为 [0.6.0 / 24eee0c](https://github.com/qttkx213/WeType-COUI/commit/24eee0cf63e42406a8cea1bc4efd6283f1c6befa)。面板、COUI 动效、桌面设置、输入法适配与示例截图沿用上游。JunGuJiang 维护的改动包括按键折射、自定义图片、可读性设置和面板背景适配。

## 上游依赖

- 桌面设置使用 AndroidX Activity Compose 和 Jetpack Compose，适用 Apache-2.0。 [AndroidX 源码](https://github.com/androidx/androidx) · [许可](app/src/main/resources/META-INF/notices/Apache-2.0.txt)

- 普通键直接复用 Kyant0 的 [AndroidLiquidGlass · e09a0cb](https://github.com/Kyant0/AndroidLiquidGlass/blob/e09a0cb02de6d566c9de0070fcd3329d759ea005/backdrop/src/commonMain/kotlin/com/kyant/backdrop/internal/Shaders.kt) 的圆角距离场、折射和默认高光着色器。Copyright 2025 Kyant，按 [Apache-2.0](https://github.com/Kyant0/AndroidLiquidGlass/blob/e09a0cb02de6d566c9de0070fcd3329d759ea005/LICENSE) 使用。源码见 [GlassShaders.kt](app/src/main/java/local/wetype/couiglass/GlassShaders.kt)，保留原着色器，改用 Android Canvas 和 RenderNode 传参。材质参数来自 [ControlCenterContent](https://github.com/Kyant0/AndroidLiquidGlass/blob/e09a0cb02de6d566c9de0070fcd3329d759ea005/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/destinations/ControlCenterContent.kt) 和 [LiquidButton](https://github.com/Kyant0/AndroidLiquidGlass/blob/e09a0cb02de6d566c9de0070fcd3329d759ea005/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidButton.kt)，根据按键尺寸和可读性调整。按压和回弹沿用 COUI-Kit。

- `io.github.libxposed:service:102.0.0` 提供 LSPosed 模块设置与远程偏好存储，适用 Apache-2.0。 [libxposed Service 源码](https://github.com/libxposed/service/tree/102.0.0) · [许可](https://github.com/libxposed/service/blob/102.0.0/LICENSE)
- `io.github.itoseo:coui:17.0.2` 在构建时从 Maven Central 获取。该库的原创源码适用 MPL-2.0，库内的第三方资源保留各自的权利声明。 [COUI-Kit 许可与来源](https://github.com/ItosEO/COUI-Kit/blob/v17.0.2/NOTICE)
- 分段、分页和其他绘制及动画细节参考 suqi8/coui。移植部分保留 Apache-2.0 与原署名。 [suqi8/coui 许可](https://github.com/suqi8/coui/blob/0f870e322242f25de6302e4cee6760146d014da0/LICENSE)
- 区域模糊代码参考 MOS液态输入，保留 Apache-2.0 与原署名。 [MOS液态输入署名](https://github.com/superboyyy/mos-input-glass/blob/30cefd98fa0324073727bc7dba9288c2024c7503/NOTICE)
- 0.4.6 的工具页转场参考 Material Components for Android 的顺序淡入淡出。
  [FadeThroughProvider](https://github.com/material-components/material-components-android/blob/ca5b9e4ca22b23adc8f50e178f267793ac741ca4/lib/java/com/google/android/material/transition/FadeThroughProvider.java) · [Apache-2.0](https://github.com/material-components/material-components-android/blob/ca5b9e4ca22b23adc8f50e178f267793ac741ca4/LICENSE)
- 浅色键盘底板的配色参考 Apple iOS 27 UI Kit 和 Apple 的键盘图示。 [Apple UI Kit](https://www.sketch.com/s/04c24d8b-38fb-4afb-8836-36617e022f02/f/DE3EB3A7-81F3-4C60-90E3-BDBDBF201EB0#Inspect) · [Virtual Keyboards](https://developer.apple.com/design/human-interface-guidelines/virtual-keyboards)

## 截图

README 的截图展示模块运行效果。画面中的输入法名称、标识和原有 UI 归相应权利人所有。
