package com.fallen.domain.model

/** Owner id of a learner who has not signed in; their data stays on this device. */
internal const val GUEST_OWNER = "guest"

/** Owner id of the sample-data demo. */
internal const val DEMO_OWNER = "demo"

/** True for a real account id rather than the guest or demo owner. */
internal fun isAccountOwner(owner: String) = owner != GUEST_OWNER && owner != DEMO_OWNER
