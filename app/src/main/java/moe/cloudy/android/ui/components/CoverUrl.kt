package moe.cloudy.android.ui.components

import moe.cloudy.android.data.netease.secureUrl

/** A cover at the size asked, over https as the app requires. */
fun sizedCover(url: String, px: Int): String =
    if (url.isEmpty()) "" else secureUrl(url) + "?param=${px}y${px}"
