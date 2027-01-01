package io.github.aedev.flow.bilibili

import java.io.IOException

// Failure kinds; mapped by type.

/** Failures with a dedicated player panel (`bilibiliError`). */
sealed interface BilibiliExplained

/** Bilibili failure, apart from plain network error. */
sealed class BilibiliException(
    message: String,
) : Exception(message)

class BilibiliContentNotAvailableException(
    message: String,
) : BilibiliException(message)

class BilibiliGeoRestrictedException(
    message: String,
) : BilibiliException(message)

class BilibiliPaidContentException(
    message: String,
) : BilibiliException(message)

/** Risk control refusal: HTTP 412, [RISK_CONTROL_CODES], captcha voucher. */
class BilibiliBlockedException(
    message: String,
) : BilibiliException(message),
    BilibiliExplained

/** Server answered without API content. */
class BilibiliHttpException(
    status: Int,
    referer: String,
) : IOException("HTTP $status for a request from $referer")

/** Room cannot be played live. */
sealed class BilibiliLiveException(
    message: String,
) : BilibiliException(message),
    BilibiliExplained

class BilibiliLiveNotStartedException(
    message: String,
) : BilibiliLiveException(message)

/** Room replays uploads; unsupported by live player. */
class BilibiliLiveRebroadcastException(
    message: String,
) : BilibiliLiveException(message)
