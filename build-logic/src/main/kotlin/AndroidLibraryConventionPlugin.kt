import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")

        extensions.configure<LibraryExtension> {
            compileSdk {
                version = release(37) {
                    minorApiLevel = 2
                }
            }

            defaultConfig {
                minSdk = 28
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }

            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_25
                targetCompatibility = JavaVersion.VERSION_25
            }
        }

        tasks.withType<KotlinCompile>().configureEach {
            compilerOptions.jvmTarget.set(JvmTarget.JVM_25)
            // runCatching 的结果在全项目里普遍是有意丢弃的（关闭、释放、清理等尽力而为的操作），
            // 关掉 Kotlin 2.5 新增的「未使用返回值」警告，避免编译输出被这类提示刷屏
            compilerOptions.freeCompilerArgs.add("-Xwarning-level=RETURN_VALUE_NOT_USED:disabled")
            compilerOptions.freeCompilerArgs.add("-Xwarning-level=RETURN_VALUE_NOT_USED_COERCION:disabled")
        }
    }
}
