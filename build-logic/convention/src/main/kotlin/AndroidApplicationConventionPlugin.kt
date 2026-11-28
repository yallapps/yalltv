import com.android.build.api.dsl.ApplicationExtension
import com.yallapps.yalltv.buildlogic.YallSdk
import com.yallapps.yalltv.buildlogic.configureKotlinAndroid
import com.yallapps.yalltv.buildlogic.libs
import com.yallapps.yalltv.buildlogic.pluginId
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(libs.pluginId("android-application"))
        pluginManager.apply(libs.pluginId("kotlin-android"))

        extensions.configure<ApplicationExtension> {
            configureKotlinAndroid(this)
            defaultConfig.targetSdk = YallSdk.TARGET
            buildFeatures.buildConfig = true
        }
    }
}
