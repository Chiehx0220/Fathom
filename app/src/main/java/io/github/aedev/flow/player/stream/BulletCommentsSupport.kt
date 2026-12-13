package io.github.aedev.flow.player.stream

import io.github.aedev.flow.data.model.isBilibiliServiceId

/** Danmaku overlay support by service id (`BULLET_COMMENTS` also matches YouTube live chat). */
fun serviceSupportsBulletComments(serviceId: Int): Boolean = serviceId.isBilibiliServiceId
