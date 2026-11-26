plugins {
    alias(libs.plugins.lime.android.library.compose)
    alias(libs.plugins.lime.android.hilt)
}

android {
    namespace = "xyz.larkzhh.lime.feature"
}

dependencies {
    implementation(project(":core"))

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.navigation.compose)

    // 基础
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.paging.compose)
    implementation(libs.kotlinx.coroutines.play.services)

    // 权限 / 存储 / 序列化 / 网络
    implementation(libs.accompanist.permissions)
    implementation(libs.mmkv)
    implementation(libs.gson)
    implementation(libs.okhttp3)

    // 媒体
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.coil.video)
    implementation(libs.coil.compose)

    // 发布 / 编辑
    implementation(libs.ucrop)
    implementation(libs.telephoto.zoomable.image.coil3)
    implementation(libs.reorderable)

    // 视频 / 弹幕 / 动画 / 返回手势
    implementation(libs.compose.danmaku)
    implementation(libs.lottie.compose)
    implementation(libs.swipe.back)

    // 扫码
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    runtimeOnly(libs.androidx.camera.camera2)
    implementation(libs.mlkit.barcode.scanning)

    // 翻译
    implementation(libs.mlkit.translate)

    // 小组件 / 后台
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.appwidget.preview)
    implementation(libs.androidx.glance.preview)
    implementation(libs.androidx.work.runtime)
}
