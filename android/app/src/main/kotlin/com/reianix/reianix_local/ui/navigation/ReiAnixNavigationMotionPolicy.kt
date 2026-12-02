package com.reianix.reianix_local.ui.navigation

/** Pure policy: Navigation owns entry identity, not just a route pattern. */
internal enum class ReiAnixRouteAnimation { NONE, STANDARD, DETAILS, PROFILE }

/**
 * Recommendations share the same route pattern but are different back-stack
 * entries; their transitions must not disappear. Re-selecting the same entry
 * never starts another animation. Only the four root tab switches are immediate;
 * internal screens keep their original transition policy.
 */
internal fun reiAnixRouteAnimation(
    fromRoute: String?,
    toRoute: String?,
    sameEntry: Boolean,
    systemAnimationsEnabled: Boolean,
): ReiAnixRouteAnimation {
    if (sameEntry || !systemAnimationsEnabled) return ReiAnixRouteAnimation.NONE
    // Switch root tabs directly, without fading or scaling the whole screen.
    if (reiAnixIsPrimaryTabTransition(fromRoute, toRoute)) return ReiAnixRouteAnimation.NONE
    if (fromRoute == ReiAnixRoutes.DETAILS ||
        toRoute == ReiAnixRoutes.DETAILS ||
        fromRoute == ReiAnixRoutes.ANILIST_DETAILS ||
        toRoute == ReiAnixRoutes.ANILIST_DETAILS
    ) return ReiAnixRouteAnimation.DETAILS
    if (fromRoute == ReiAnixRoutes.PROFILE || toRoute == ReiAnixRoutes.PROFILE) {
        return ReiAnixRouteAnimation.PROFILE
    }
    return ReiAnixRouteAnimation.STANDARD
}

/** The four persistent tabs share a single motion contract in either direction. */
internal fun reiAnixIsPrimaryTabTransition(fromRoute: String?, toRoute: String?): Boolean {
    fun isPrimary(route: String?) = when (route) {
        ReiAnixRoutes.HOME, ReiAnixRoutes.LIBRARY, ReiAnixRoutes.SEARCH, ReiAnixRoutes.SETTINGS -> true
        else -> false
    }
    return fromRoute != toRoute && isPrimary(fromRoute) && isPrimary(toRoute)
}
