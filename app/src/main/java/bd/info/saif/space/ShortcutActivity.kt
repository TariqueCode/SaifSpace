package bd.info.saif.space

import android.app.Activity
import android.os.Bundle
import java.util.concurrent.Executors

class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = intent.getStringExtra("pkg")
        val user = intent.getIntExtra("user", 0)
        if (pkg != null) {
            Executors.newSingleThreadExecutor().execute {
                Engine.waitReady(10000)
                Engine.launch(pkg, user)
            }
        }
        finish()
    }
}
