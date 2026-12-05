import androidx.compose.ui.window.ComposeUIViewController
import com.example.ui.AppContent
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController {
    AppContent()
}
