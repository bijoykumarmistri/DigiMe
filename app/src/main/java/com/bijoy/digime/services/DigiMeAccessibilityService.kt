package com.bijoy.digime.services

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.bijoy.digime.DigiMeApplication

/**
 * Step 1 stub AccessibilityService for assisted reply workflows on messaging apps.
 */
class DigiMeAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        (application as? DigiMeApplication)?.container?.logger?.info(
            TAG,
            "Accessibility service connected (stub)."
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Stub: UI inspection and assisted drafting will be implemented in later steps.
    }

    override fun onInterrupt() {
        // Stub: no-op for Step 1.
    }

    private companion object {
        const val TAG = "DigiMeAccessibility"
    }
}
