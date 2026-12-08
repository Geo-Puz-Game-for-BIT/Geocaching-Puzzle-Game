拼迹校园地标寻宝
题目3第4组 源代码交付说明
交付日期：2026-12-08

一、版本与目录
本包包含完整自研客户端、API实现、数据迁移、自动化测试和必要图像资源。具体源码SHA见submission/version.json；Git历史见submission/history.bundle及git-log.txt；完整目录见submission/source-index.txt，逐文件哈希见submission/file-manifest.json。
android-app/app/src/main/java/com/bitse/geotreasure/app 是应用入口和依赖容器。
core 是账号、定位、地图、相机与打卡规则；data 是网络、仓储、账号运行时和草稿存储。
feature 是地图、地标详情、账号、相机、结果、拼图与我的记录页面；navigation 是导航和权限、业务忙接线。
android-app/app/src/main/assets及res是运行资源，src/test是JVM自动化测试。
cloudbase/functions/api是业务API；shared与src是共享类型、数据适配及服务入口；migrations是SQL迁移，tests是后端测试。
api-tests是Bruno集合。docs/api保留机器可读OpenAPI和夹具。tools是数据检查脚本，design是已跟踪设计资产，submission是本次交付证据。

二、Android复现
使用JDK17、Android SDK36、Build Tools35.0.0。Gradle8.13、AGP8.13.2和Kotlin2.2.21由项目锁定。
复制android-app/local.properties.example为local.properties，填写sdk.dir。AMAP_API_KEY须绑定com.bitse.geotreasure和签名SHA-1，API_BASE_URL使用负责人提供的有效地址。example.com只是模板，不是可用后端。
在android-app目录执行：
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --max-workers=2
首次构建需要联网下载依赖，已有完整缓存时才可使用--offline。中文路径可执行scripts/verify-windows.ps1。APK输出为app/build/outputs/apk/debug/app-debug.apk。
没有Key时可使用演示地图；真实账号登录和在线打卡仍需有效后端，不能把演示底图当作完整离线玩法。

三、后端复现
Node.js版本24.20.0。在根目录执行npm ci，复制cloudbase/.env.example为cloudbase/.env并填写私有参数。
在根目录执行npm run typecheck、npm test、npm run api:contract，执行npm run dev启动本地HTTP入口。服务默认监听127.0.0.1:3000。模拟器可使用10.0.2.2，USB真机可通过adb reverse tcp:3000 tcp:3000转发，不可直接将手机的127.0.0.1视为电脑。
云端运行时为Nodejs20.19，构建使用npm run build:cloud --workspace @geotreasure/cloudbase。部署以cloudbase/cloudbaserc.json及package.json为准，须由D确认目标环境、秘密变量、数据库和存储后执行，不在没有凭据时登记完整在线链路通过。

四、配置管理
执行git clone submission/history.bundle restored-project可恢复交付提交历史，按version.json核对HEAD。源码目录可直接导入Android Studio。本包未包含.git运行目录、个人配置、用户照片或设备轨迹。历史档案保留原始提交说明，当前交付要求以本说明及合并PDF为准。

五、依赖及资源
依赖通过Gradle与npm锁定，不提交node_modules、Gradle缓存或c:geo参考源码。Gradle Wrapper JAR为必要构建启动工具，随工程保留。第三方调用及资源来源见submission/第三方依赖与资源说明.txt。图片素材为运行资源，不等于自研代码；已有素材来源记录随包保留，不补造权属或授权证明。

六、使用和测试边界
本项目支持真实行走揭雾、地标发现、定位范围门控、拍照、人脸初检、提交反馈、碎片拼图和账号中心。人脸初检不识别背景建筑。
R6保留旧开发者调试入口。真实探索与验收应关闭调试显示。交付版本0.1.0-integration-r6-20261208，versionCode为6，后续R7和R8演示调整不纳入。
现有294项Android单测通过。最终整理后重建结果与全部验收边界见合并PDF及submission证据。用户已确认近两日户外联测主链跑通，原始现场记录待归档；详情重复点击风险及线上数据版本仍需跟踪，不将旧版本或其他模块回执直接写成本轮现场通过。
AI辅助内容在对应代码注释中标注，实际工具过程与人工核验记录汇总于题目3第4组-测试及交付文档.pdf。
