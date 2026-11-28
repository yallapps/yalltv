import com.android.build.api.dsl.LibraryExtension
import com.yallapps.yalltv.buildlogic.YallSdk
import com.yallapps.yalltv.buildlogic.configureKotlinAndroid
import com.yallapps.yalltv.buildlogic.libs
import com.yallapps.yalltv.buildlogic.pluginId
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(libs.pluginId("android-library"))
        pluginManager.apply(libs.pluginId("kotlin-android"))

        extensions.configure<LibraryExtension> {
            configureKotlinAndroid(this)
            testOptions.targetSdk = YallSdk.TARGET
            lint.targetSdk = YallSdk.TARGET
            // Namespace derived from the module path, e.g. :core:database -> com.yallapps.yalltv.core.database
            namespace = "com.yallapps.yalltv" + path.replace(':', '.').replace('-', '_')
        }
    }
}
