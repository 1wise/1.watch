#!/usr/bin/env bash
# ==============================================================================
# Timestamp: 2026-12-09
# Version: 0.5.0-alpha
# Author & Credits: https://www.alawise.es/1-s
# Populates SVG, WFF XML, Kotlin GNSS provider, and AndroidManifest files,
# rasterizes dial PNGs, builds debug APK, and deploys to the Wear OS emulator.
# ==============================================================================

set -euo pipefail

# System & environment paths (Latin/Greek roots)
via_rad="$(pwd)"
chr_ts="$(date +%Y-%m-%d)"

# Application directories (abbreviated Spanish)
dir_ast="${via_rad}/assets"
dir_src="${via_rad}/app/src/main"
dir_ktl="${dir_src}/java/es/panipsys/watchface/gnss"
dir_res="${dir_src}/res"
dir_drw="${dir_res}/drawable-nodpi"

echo "[*] Writing PanIpSys Watch Face source files (${chr_ts})..."

# 1. Master observatory SVG (polar rings, 60 ticks, 12 hour marks, 4 cardinals, violet halo)
cat << 'EOF' > "${dir_ast}/skyplot_grid_bg.svg"
<?xml version="1.0" encoding="utf-8"?>
<!--
  Timestamp: 2026-12-09
  Version: 0.5.0-alpha
  Author & Credits: https://www.alawise.es/1-s
  Master 450x450 observatory dial SVG featuring an outer indigo/violet halo,
  60 radial tick marks, 12 hour markers, and polar elevation rings.
-->
<svg xmlns="http://www.w3.org/2000/svg" width="450" height="450" viewBox="0 0 450 450">
  <defs>
    <radialGradient id="bg_obs" cx="50%" cy="50%" r="50%">
      <stop offset="0%" stop-color="#0E1217" />
      <stop offset="82%" stop-color="#11161D" />
      <stop offset="100%" stop-color="#090C10" />
    </radialGradient>
    <filter id="halo_violet" x="-15%" y="-15%" width="130%" height="130%">
      <feGaussianBlur stdDeviation="3.5" result="blur" />
      <feMerge>
        <feMergeNode in="blur" />
        <feMergeNode in="SourceGraphic" />
      </feMerge>
    </filter>
  </defs>

  <rect width="450" height="450" fill="url(#bg_obs)" />

  <!-- Polar elevation rings (0 deg horizon = r188, 30 deg = r125.3, 60 deg = r62.7) -->
  <g stroke="#242E3D" stroke-width="1" fill="none">
    <circle cx="225" cy="225" r="188" />
    <circle cx="225" cy="225" r="125.3" />
    <circle cx="225" cy="225" r="62.7" />
    <line x1="37" y1="225" x2="413" y2="225" />
    <line x1="225" y1="37" x2="225" y2="413" />
  </g>

  <!-- 60 minute ticks -->
  <circle cx="225" cy="225" r="192" fill="none" stroke="#5A6270" stroke-width="6"
          stroke-dasharray="2.0 18.106" stroke-dashoffset="1.0" />

  <!-- 12 hour markers -->
  <circle cx="225" cy="225" r="190" fill="none" stroke="#E2E8F0" stroke-width="12"
          stroke-dasharray="2.5 96.983" stroke-dashoffset="1.25" />

  <!-- 4 cardinal markers emphasized (N, E, S, W) -->
  <g stroke="#FFFFFF" stroke-width="3.2" stroke-linecap="round">
    <line x1="225" y1="18" x2="225" y2="34" />
    <line x1="432" y1="225" x2="416" y2="225" />
    <line x1="225" y1="432" x2="225" y2="416" />
    <line x1="18" y1="225" x2="34" y2="225" />
  </g>

  <!-- Outer violet/indigo ring with soft glow -->
  <circle cx="225" cy="225" r="215" fill="none" stroke="#7C5CFF" stroke-width="2"
          filter="url(#halo_violet)" />
</svg>
EOF

# 2. Low-luminance Always-On Display (AOD) SVG
cat << 'EOF' > "${dir_ast}/skyplot_aod_outline.svg"
<?xml version="1.0" encoding="utf-8"?>
<!--
  Timestamp: 2026-12-09
  Version: 0.5.0-alpha
  Author & Credits: https://www.alawise.es/1-s
  Minimal low-luminance Always-On Display (AOD) outline for OLED burn-in safety.
-->
<svg xmlns="http://www.w3.org/2000/svg" width="450" height="450" viewBox="0 0 450 450">
  <rect width="450" height="450" fill="#000000" />
  <circle cx="225" cy="225" r="215" fill="none" stroke="#3B2E7A" stroke-width="1.2" />
  <g stroke="#64748B" stroke-width="2" stroke-linecap="round">
    <line x1="225" y1="19" x2="225" y2="33" />
    <line x1="431" y1="225" x2="417" y2="225" />
    <line x1="225" y1="431" x2="225" y2="417" />
    <line x1="19" y1="225" x2="33" y2="225" />
  </g>
</svg>
EOF

# 3. Unified Watch Face Format XML (res/raw/watchface.xml)
cat << 'EOF' > "${dir_res}/raw/watchface.xml"
<?xml version="1.0" encoding="utf-8"?>
<!--
  Timestamp: 2026-12-09
  Version: 0.5.0-alpha
  Author & Credits: https://www.alawise.es/1-s
  Unified Watch Face Format (WFF) dial featuring:
    - Shorter 23-segment peripheral ring (15s quick-pulse window)
    - 16 discrete color-coded PanIpSys peripheral markers (Blue/Green/Yellow/Red x4)
    - Luminous heart-rate pulse indicator (no raw BPM digits displayed)
    - Stylized cardiogram trace, GNSS skyplot slot, 16/23 readout & classic hands
-->
<WatchFace width="450" height="450" clipShape="CIRCLE">

  <UserConfigurations>
    <ListConfiguration id="cfg_mod_esf" displayName="Dial View" defaultValue="0">
      <ListOption id="0" displayName="Full Observatory (Skyplot + Cardio + 16/23)" />
      <ListOption id="1" displayName="GNSS Skyplot Only" />
      <ListOption id="2" displayName="Cardio Pulse + 23-Step Ring" />
    </ListConfiguration>
  </UserConfigurations>

  <Scene>
    <!-- 1. Observatory backdrop & polar elevation rings -->
    <PartImage x="0" y="0" width="450" height="450">
      <Image resource="skyplot_grid_bg" />
      <Variant mode="AMBIENT" target="alpha" value="35" />
    </PartImage>

    <!-- 2. GNSS polar skyplot complication layer (rendered beneath hands) -->
    <ComplicationSlot slotId="10" x="0" y="0" width="450" height="450"
                      supportedTypes="PHOTO_IMAGE" isCustomizable="TRUE">
      <DefaultProviderPolicy defaultSystemProvider="EMPTY"
                             defaultProviderPolicy="PROVIDER_CONFIGURABLE" />
      <Variant mode="AMBIENT" target="alpha" value="0" />
      <Complication type="PHOTO_IMAGE">
        <PartImage x="0" y="0" width="450" height="450">
          <Image resource="[COMPLICATION.PHOTO_IMAGE]" />
        </PartImage>
      </Complication>
    </ComplicationSlot>

    <!-- 3. 16 discrete PanIpSys peripheral markers (r=199 -> circ=1250.35, step=78.15) -->
    <Group x="0" y="0" width="450" height="450" pivotX="225" pivotY="225">
      <Variant mode="AMBIENT" target="alpha" value="40" />
      <Transform target="angle" value="-90" />

      <!-- Quadrant 1: Blue, Green, Yellow, Red -->
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#2563EB" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="0.0" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#16A34A" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-78.15" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#EAB308" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-156.30" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#DC2626" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-234.45" />
        </Ellipse>
      </PartDraw>

      <!-- Quadrant 2: Blue, Green, Yellow, Red -->
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#2563EB" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-312.60" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#16A34A" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-390.75" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#EAB308" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-468.90" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#DC2626" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-547.05" />
        </Ellipse>
      </PartDraw>

      <!-- Quadrant 3: Blue, Green, Yellow, Red -->
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#2563EB" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-625.20" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#16A34A" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-703.35" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#EAB308" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-781.50" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#DC2626" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-859.65" />
        </Ellipse>
      </PartDraw>

      <!-- Quadrant 4: Blue, Green, Yellow, Red -->
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#2563EB" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-937.80" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#16A34A" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-1015.95" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#EAB308" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-1094.10" />
        </Ellipse>
      </PartDraw>
      <PartDraw x="0" y="0" width="450" height="450">
        <Ellipse x="26" y="26" width="398" height="398">
          <Stroke color="#DC2626" thickness="3.5" cap="ROUND" dashArray="10.0, 1240.35" dashOffset="-1172.25" />
        </Ellipse>
      </PartDraw>
    </Group>

    <!-- 4. Shorter 23-segment peripheral ring (r=206 -> 15s quick-pulse reference) -->
    <PartDraw x="19" y="19" width="412" height="412">
      <Variant mode="AMBIENT" target="alpha" value="40" />
      <Transform target="alpha" value="[CONFIGURATION.cfg_mod_esf] == 1 ? 35 : 210" />
      <Ellipse x="0" y="0" width="412" height="412">
        <Stroke color="#7C5CFF" thickness="3.5" cap="ROUND" dashArray="14.0, 42.275" dashOffset="0.0" />
      </Ellipse>
    </PartDraw>

    <!-- Active step marker sweeping across the 23 shorter segments in 15s -->
    <Group x="225" y="225" width="450" height="450" pivotX="0" pivotY="0">
      <Variant mode="AMBIENT" target="alpha" value="0" />
      <Transform target="angle"
                 value="floor((([MILLISECOND] + [SECOND] * 1000) % 15000) / (15000.0 / 23.0)) * (360.0 / 23.0)" />
      <PartDraw x="-5" y="-211" width="10" height="10">
        <Ellipse x="0" y="0" width="10" height="10">
          <Fill color="#38BDF8" />
        </Ellipse>
      </PartDraw>
    </Group>

    <!-- 5. Stylized cardiogram waveform (no raw BPM digits) -->
    <PartDraw x="115" y="274" width="220" height="40">
      <Variant mode="AMBIENT" target="alpha" value="40" />
      <Transform target="alpha" value="[CONFIGURATION.cfg_mod_esf] == 1 ? 0 : 210" />
      <Path>
        <MoveTo x="0" y="20" />
        <LineTo x="55" y="20" />
        <LineTo x="72" y="16" />
        <LineTo x="84" y="24" />
        <LineTo x="96" y="4" />
        <LineTo x="108" y="36" />
        <LineTo x="120" y="13" />
        <LineTo x="134" y="20" />
        <LineTo x="220" y="20" />
        <Stroke color="#FF4D8D" thickness="2.2" cap="ROUND" join="ROUND" />
      </Path>
    </PartDraw>

    <!-- 6. PanIpSys 16/23 cyclic readout (epoch 2020-06-22T00:00:00Z = 1592784000000 ms) -->
    <PartText x="75" y="322" width="300" height="28" align="CENTER">
      <Variant mode="AMBIENT" target="alpha" value="90" />
      <Transform target="alpha" value="[CONFIGURATION.cfg_mod_esf] == 1 ? 0 : 230" />
      <Template>
        <Text>16/23 %02d:%02d:%02d:%02d</Text>
        <Parameter expression="floor(((([UTC_TIMESTAMP] - 1592784000000.0) % 86400000.0) / 86400000.0) * 16.0)" />
        <Parameter expression="floor((((([UTC_TIMESTAMP] - 1592784000000.0) % 86400000.0) / 86400000.0) * 16.0 * 23.0) % 23.0)" />
        <Parameter expression="floor((((([UTC_TIMESTAMP] - 1592784000000.0) % 86400000.0) / 86400000.0) * 16.0 * 23.0 * 16.0) % 16.0)" />
        <Parameter expression="floor((((([UTC_TIMESTAMP] - 1592784000000.0) % 86400000.0) / 86400000.0) * 16.0 * 23.0 * 16.0 * 23.0) % 23.0)" />
      </Template>
      <Font family="SYNC_TO_DEVICE" size="13" color="#A8C5FF" />
    </PartText>

    <!-- 7. Classic analog hands + luminous pulse beacon driven by [HEART_RATE] -->
    <AnalogClock x="0" y="0" width="450" height="450">
      <HourHand x="220" y="115" width="10" height="145" pivotX="5" pivotY="110">
        <Variant mode="AMBIENT" target="alpha" value="200" />
        <PartDraw>
          <Rectangle x="2" y="10" width="6" height="115" cornerRadiusX="3" cornerRadiusY="3">
            <Fill color="#F5F7FA" />
          </Rectangle>
        </PartDraw>
      </HourHand>

      <MinuteHand x="221" y="65" width="8" height="195" pivotX="4" pivotY="160">
        <Variant mode="AMBIENT" target="alpha" value="200" />
        <PartDraw>
          <Rectangle x="2" y="8" width="4" height="162" cornerRadiusX="2" cornerRadiusY="2">
            <Fill color="#FFFFFF" />
          </Rectangle>
        </PartDraw>
      </MinuteHand>

      <SecondHand x="223" y="45" width="4" height="225" pivotX="2" pivotY="180">
        <Variant mode="AMBIENT" target="alpha" value="0" />
        <PartDraw>
          <Line x1="2" y1="180" x2="2" y2="12" thickness="2.5">
            <Stroke color="#FF1E6E" />
          </Line>
        </PartDraw>
      </SecondHand>

      <!-- Luminous heart-rate pulse indicator at center hub -->
      <PartDraw x="210" y="210" width="30" height="30" pivotX="15" pivotY="15">
        <Variant mode="AMBIENT" target="alpha" value="90" />
        <Transform target="alpha"
                   value="115 + 140 * (0.5 + 0.5 * sin([SECOND] * 3.14159 * ([HEART_RATE] / 30.0)))" />
        <Transform target="scaleX"
                   value="0.93 + 0.12 * (0.5 + 0.5 * sin([SECOND] * 3.14159 * ([HEART_RATE] / 30.0)))" />
        <Transform target="scaleY"
                   value="0.93 + 0.12 * (0.5 + 0.5 * sin([SECOND] * 3.14159 * ([HEART_RATE] / 30.0)))" />
        <Ellipse x="0" y="0" width="30" height="30">
          <Fill color="#FF1E6E" />
          <Stroke color="#2B303A" thickness="4" />
        </Ellipse>
      </PartDraw>
    </AnalogClock>
  </Scene>
</WatchFace>
EOF

# 4. GNSS Skyplot Complication Provider (Kotlin)
cat << 'EOF' > "${dir_ktl}/GnssSkyplotProvider.kt"
/*
 * Timestamp: 2026-12-09
 * Version: 0.5.0-alpha
 * Author & Credits: https://www.alawise.es/1-s
 * Wear OS ComplicationDataSourceService rendering a polar GNSS skyplot
 * bitmap (azimuth + elevation) for the PanIpSys watch face.
 */

package es.panipsys.watchface.gnss

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PhotoImageComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import kotlin.math.cos
import kotlin.math.sin

class GnssSkyplotProvider : ComplicationDataSourceService() {

    private var usr_sat_cnt: Int = 0
    private var gnss_ult_bmp: Bitmap? = null
    private val dmn_hnd = Handler(Looper.getMainLooper())

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        if (type != ComplicationType.PHOTO_IMAGE) return null
        val bmp_prv = renderSkyplotBitmap(emptyList())
        return buildPhotoImageData(bmp_prv, "GNSS Skyplot")
    }

    override fun onComplicationRequest(
        request: ComplicationRequest,
        listener: ComplicationRequestListener
    ) {
        if (request.complicationType != ComplicationType.PHOTO_IMAGE) {
            listener.onComplicationData(null)
            return
        }

        val has_loc = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!has_loc) {
            val bmp_no_perm = renderSkyplotBitmap(emptyList())
            listener.onComplicationData(buildPhotoImageData(bmp_no_perm, "Location required"))
            return
        }

        val loc_mgr = getSystemService(LocationManager::class.java)
        val sat_pts = mutableListOf<SatPoint>()

        val cb_gnss = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                sat_pts.clear()
                for (i in 0 until status.satelliteCount) {
                    val el_deg = status.getElevationDegrees(i)
                    val az_deg = status.getAzimuthDegrees(i)
                    val sv_id = status.getSvid(i)
                    val c_type = status.getConstellationType(i)
                    if (el_deg >= 0f) {
                        sat_pts.add(SatPoint(sv_id, az_deg, el_deg, c_type))
                    }
                }
                usr_sat_cnt = sat_pts.size
            }
        }

        try {
            loc_mgr?.registerGnssStatusCallback(cb_gnss, dmn_hnd)
        } catch (_: SecurityException) {
            // Fallback gracefully if permission was revoked mid-request
        }

        dmn_hnd.postDelayed({
            try {
                loc_mgr?.unregisterGnssStatusCallback(cb_gnss)
            } catch (_: Exception) {
            }
            val bmp_out = renderSkyplotBitmap(sat_pts.toList())
            gnss_ult_bmp = bmp_out
            val label_txt = "GNSS: $usr_sat_cnt sats"
            listener.onComplicationData(buildPhotoImageData(bmp_out, label_txt))
        }, 1200L)
    }

    private fun renderSkyplotBitmap(pts: List<SatPoint>): Bitmap {
        val sz = 450
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val cnv = Canvas(bmp)
        val cx = sz / 2f
        val cy = sz / 2f
        val max_r = 188f

        val dot_paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val lbl_paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 13f
            color = Color.parseColor("#D8E2F0")
        }

        for (pt in pts) {
            val norm_r = ((90f - pt.elDeg).coerceIn(0f, 90f) / 90f) * max_r
            val rad = Math.toRadians((pt.azDeg - 90.0))
            val px = cx + (norm_r * cos(rad)).toFloat()
            val py = cy + (norm_r * sin(rad)).toFloat()

            dot_paint.color = constellationColor(pt.constellation)
            cnv.drawCircle(px, py, 4.5f, dot_paint)
            cnv.drawText(pt.svId.toString(), px + 6f, py + 4f, lbl_paint)
        }
        return bmp
    }

    private fun constellationColor(constellation: Int): Int = when (constellation) {
        GnssStatus.CONSTELLATION_GPS -> Color.parseColor("#38BDF8")
        GnssStatus.CONSTELLATION_GALILEO -> Color.parseColor("#4ADE80")
        GnssStatus.CONSTELLATION_GLONASS -> Color.parseColor("#FB7185")
        GnssStatus.CONSTELLATION_BEIDOU -> Color.parseColor("#FACC15")
        else -> Color.parseColor("#C084FC")
    }

    private fun buildPhotoImageData(bmp: Bitmap, desc: String): ComplicationData {
        val icon = Icon.createWithBitmap(bmp)
        return PhotoImageComplicationData.Builder(
            largeImage = icon,
            contentDescription = PlainComplicationText.Builder(desc).build()
        ).build()
    }

    private data class SatPoint(
        val svId: Int,
        val azDeg: Float,
        val elDeg: Float,
        val constellation: Int
    )
}
EOF

# 5. AndroidManifest.xml (WFF + BODY_SENSORS + GNSS Complication)
cat << 'EOF' > "${dir_src}/AndroidManifest.xml"
<?xml version="1.0" encoding="utf-8"?>
<!--
  Timestamp: 2026-12-09
  Version: 0.5.0-alpha
  Author & Credits: https://www.alawise.es/1-s
  AndroidManifest for PanIpSys Observatory Watch Face (WFF + Pulse + GNSS).
-->
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    >

    <uses-feature android:name="android.hardware.type.watch" />

    <uses-permission android:name="android.permission.BODY_SENSORS" />
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />

    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:supportsRtl="true">

        <meta-data
            android:name="com.google.android.wearable.standalone"
            android:value="true" />

        <property
            android:name="com.google.wear.watchface.format.version"
            android:value="2" />

        <service
            android:name="com.google.wear.watchface.format.WatchFaceService"
            android:directBootAware="true"
            android:exported="true"
            android:label="@string/watch_face_name"
            android:permission="android.permission.BIND_WALLPAPER">
            <intent-filter>
                <action android:name="android.service.wallpaper.WallpaperService" />
                <category android:name="com.google.android.wearable.watchface.category.WATCH_FACE" />
            </intent-filter>
            <meta-data
                android:name="android.service.wallpaper"
                android:resource="@xml/watch_face_info" />
            <meta-data
                android:name="com.google.android.wearable.watchface.preview"
                android:resource="@drawable/preview_panipsys" />
            <meta-data
                android:name="com.google.android.wearable.watchface.preview_circular"
                android:resource="@drawable/preview_panipsys" />
        </service>

        <service
            android:name=".gnss.GnssSkyplotProvider"
            android:exported="true"
            android:icon="@drawable/ic_gnss_sat"
            android:label="@string/gnss_provider_name"
            android:permission="com.google.android.wearable.permission.BIND_COMPLICATION_PROVIDER">
            <intent-filter>
                <action android:name="android.support.wearable.complications.ACTION_COMPLICATION_UPDATE_REQUEST" />
            </intent-filter>
            <meta-data
                android:name="android.support.wearable.complications.SUPPORTED_TYPES"
                android:value="PHOTO_IMAGE" />
            <meta-data
                android:name="android.support.wearable.complications.UPDATE_PERIOD_SECONDS"
                android:value="900" />
        </service>

    </application>
</manifest>
EOF

echo "[*] Rasterizing SVGs to 450x450 PNGs..."
rsvg-convert -w 450 -h 450 "${dir_ast}/skyplot_grid_bg.svg" -o "${dir_drw}/skyplot_grid_bg.png"
rsvg-convert -w 450 -h 450 "${dir_ast}/skyplot_grid_bg.svg" -o "${dir_drw}/preview_panipsys.png"
rsvg-convert -w 450 -h 450 "${dir_ast}/skyplot_aod_outline.svg" -o "${dir_drw}/skyplot_aod_outline.png"

echo "[*] Building debug APK..."
if [[ ! -f "${via_rad}/gradlew" ]]; then
    gradle wrapper --gradle-version 9.9.3
fi
./gradlew assembleDebug

if adb devices | grep -q "device$"; then
    echo "[*] Installing onto connected Wear OS emulator..."
    adb install -r "${via_rad}/app/build/outputs/apk/debug/app-debug.apk"
    echo "[+] Installed! Long-press the watch face in the emulator, swipe right to '+', and select 'PanIpSys 16/23 Skyplot'."
else
    echo "[+] APK built at ${via_rad}/app/build/outputs/apk/debug/app-debug.apk (no ADB device detected yet)."
fi
