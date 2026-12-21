package com.thingsenz.activbrowser.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "site_rules")
data class SiteRule(
    @PrimaryKey val host: String,
    val adBlockOff: Boolean = false,
    val camera: Boolean? = null,
    val microphone: Boolean? = null,
    val location: Boolean? = null
)

fun SiteRule.decision(feature: SiteFeature): Boolean? =
    when(feature) {
        SiteFeature.CAMERA -> camera
        SiteFeature.LOCATION -> location
        SiteFeature.MICROPHONE -> microphone
    }

fun SiteRule.with(feature: SiteFeature, allowed: Boolean?): SiteRule =
    when(feature) {
        SiteFeature.CAMERA -> copy(camera = allowed)
        SiteFeature.MICROPHONE -> copy(microphone = allowed)
        SiteFeature.LOCATION -> copy(location = allowed)
    }

