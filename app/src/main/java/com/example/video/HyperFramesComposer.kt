package com.example.video

import java.net.URI
import java.util.Locale

/**
 * Generates deterministic, HyperFrames-compatible HTML/CSS/JS compositions
 * (`data-composition-id`, `data-start`, `data-duration`, `window.__timelines`).
 *
 * Security safeguards:
 * - Every user-supplied text field is strictly HTML-escaped.
 * - Image and audio URLs are restricted to valid `https://` URLs only.
 * - Colors are restricted to a curated safe hex allowlist.
 * - Embedded CSP blocks arbitrary outbound script/connect calls.
 */
object HyperFramesComposer {

    private val ALLOWED_ACCENTS = setOf("#9BE8F5", "#CBB8FF", "#A8F0D1", "#F6C4DB", "#F2DCB0")
    private val ID_REGEX = Regex("[^a-zA-Z0-9_-]")

    fun starterComposition(
        title: String = "NOVA Creator Reel",
        aspect: HyperFramesAspect = HyperFramesAspect.VERTICAL_9_16,
        fps: Int = 30
    ): HyperFramesComposition {
        val cleanTitle = title.trim().ifEmpty { "NOVA Creator Reel" }
        return HyperFramesComposition(
            title = cleanTitle,
            aspect = aspect,
            fps = fps,
            includeThreeJsBackdrop = true,
            scenes = listOf(
                HyperFramesScene(
                    title = cleanTitle,
                    subtitle = "Crystal Glass Intro · Built with HyperFrames",
                    durationSec = 3.0f,
                    transition = HyperFramesTransition.ZOOM_SOFT,
                    accentHex = "#9BE8F5",
                    use3dOrb = true
                ),
                HyperFramesScene(
                    title = "Deterministic Motion",
                    subtitle = "HTML · CSS · WebGL 2 · Seekable Timeline",
                    durationSec = 3.5f,
                    transition = HyperFramesTransition.SLIDE_UP,
                    accentHex = "#CBB8FF",
                    use3dOrb = true
                ),
                HyperFramesScene(
                    title = "Ready for Phase 2 Render",
                    subtitle = "Cloud MP4 via @hyperframes/producer + FFmpeg",
                    durationSec = 2.5f,
                    transition = HyperFramesTransition.IRIS_GLOW,
                    accentHex = "#A8F0D1",
                    use3dOrb = true
                )
            ),
            status = CompositionStatus.READY
        )
    }

    fun escapeHtml(raw: String): String = buildString(raw.length + 16) {
        raw.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    fun sanitizeHttpsUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 400) return ""
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            if (scheme != "https" || host.isBlank()) return ""
            if (host == "localhost" || host == "127.0.0.1" || host.startsWith("169.254.") ||
                host.startsWith("10.") || host.startsWith("192.168.")
            ) {
                return ""
            }
            trimmed
        } catch (_: Exception) {
            ""
        }
    }

    fun sanitizeAccent(raw: String): String {
        val upper = raw.trim().uppercase(Locale.ROOT)
        return if (upper in ALLOWED_ACCENTS) upper else "#9BE8F5"
    }

    fun sanitizeId(raw: String): String = raw.replace(ID_REGEX, "").ifBlank { "root" }.take(32)

    fun buildHtml(composition: HyperFramesComposition): String {
        val total = composition.totalDurationSec
        val safeRootId = sanitizeId(composition.id)
        val safeAudio = sanitizeHttpsUrl(composition.audioUrl)
        val safeNarration = sanitizeHttpsUrl(composition.narrationUrl)

        var cursor = 0f
        val sceneHtml = StringBuilder()
        val sceneMetaJson = StringBuilder("[")

        composition.scenes.forEachIndexed { idx, scene ->
            val dur = scene.durationSec.coerceIn(1f, 30f)
            val start = cursor
            cursor += dur
            val accent = sanitizeAccent(scene.accentHex)
            val safeImg = sanitizeHttpsUrl(scene.imageUrl)
            val safeTitle = escapeHtml(scene.title.take(120))
            val safeSub = escapeHtml(scene.subtitle.take(200))
            val safeSceneId = sanitizeId(scene.id)

            if (idx > 0) sceneMetaJson.append(",")
            sceneMetaJson.append(
                """{"id":"$safeSceneId","start":${fmt(start)},"duration":${fmt(dur)},"transition":"${scene.transition.cssKey}","orb":${scene.use3dOrb && composition.includeThreeJsBackdrop}}"""
            )

            val imgTag = if (safeImg.isNotEmpty()) {
                """<img class="scene-bg" src="${escapeHtml(safeImg)}" alt="" crossorigin="anonymous" />"""
            } else ""

            sceneHtml.append(
                """
    <section id="scene-$safeSceneId" class="clip scene trans-${scene.transition.cssKey}" data-start="${fmt(start)}" data-duration="${fmt(dur)}" style="--accent:$accent;">
      $imgTag
      <div class="scene-scrim"></div>
      <div class="scene-content">
        <div class="pill">SCENE ${idx + 1} · ${fmt(dur)}s</div>
        <h1 class="headline">$safeTitle</h1>
        ${if (safeSub.isNotEmpty()) """<p class="subtitle">$safeSub</p>""" else ""}
        <div class="accent-bar"></div>
      </div>
    </section>"""
            )
        }
        sceneMetaJson.append("]")

        val audioTag = if (safeAudio.isNotEmpty()) {
            """<audio class="clip" data-track="music" src="${escapeHtml(safeAudio)}" data-start="0" data-duration="${fmt(total)}" preload="none"></audio>"""
        } else ""
        val narrationTag = if (safeNarration.isNotEmpty()) {
            """<audio class="clip" data-track="narration" src="${escapeHtml(safeNarration)}" data-start="0" data-duration="${fmt(total)}" preload="none"></audio>"""
        } else ""
        val subtitlesJson = composition.subtitles
            .filter { it.text.isNotBlank() && it.endSec > it.startSec }
            .joinToString(prefix = "[", postfix = "]") { cue ->
                val esc = escapeJsString(cue.text.take(160))
                """{"start":${fmt(cue.startSec.coerceAtLeast(0f))},"end":${fmt(cue.endSec.coerceAtMost(total))},"text":"$esc"}"""
            }

        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src https: data:; media-src https:; connect-src 'none';" />
<title>${escapeHtml(composition.title.take(120))} — HyperFrames</title>
<style>
  * { box-sizing: border-box; margin: 0; padding: 0; }
  html, body {
    width: 100%; height: 100%;
    overflow: hidden;
    background: #0A0C12;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    color: #F5F7FC;
  }
  #root {
    position: relative;
    width: 100%; height: 100%;
    overflow: hidden;
    background:
      radial-gradient(circle at 18% 12%, rgba(155,232,245,0.18), transparent 48%),
      radial-gradient(circle at 86% 24%, rgba(203,184,255,0.20), transparent 46%),
      radial-gradient(circle at 22% 88%, rgba(168,240,209,0.14), transparent 50%),
      linear-gradient(180deg, #0A0C12 0%, #101421 100%);
  }
  #orb3d {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
    z-index: 1;
    opacity: 0.92;
  }
  .scene {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 20px;
    opacity: 0;
    pointer-events: none;
    z-index: 2;
    will-change: opacity, transform;
  }
  .scene-bg {
    position: absolute;
    inset: 0;
    width: 100%; height: 100%;
    object-fit: cover;
    opacity: 0.42;
    z-index: 0;
  }
  .scene-scrim {
    position: absolute;
    inset: 0;
    background: radial-gradient(circle at center, rgba(10,12,18,0.25) 0%, rgba(10,12,18,0.72) 100%);
    z-index: 1;
  }
  .scene-content {
    position: relative;
    z-index: 2;
    width: 100%;
    max-width: 92%;
    text-align: center;
    padding: 18px 16px;
    border-radius: 20px;
    background: rgba(255,255,255,0.08);
    border: 1px solid rgba(255,255,255,0.24);
    box-shadow: 0 12px 32px rgba(0,0,0,0.36), inset 0 1px 0 rgba(255,255,255,0.25);
  }
  .pill {
    display: inline-block;
    padding: 4px 10px;
    border-radius: 999px;
    font-size: 9px;
    letter-spacing: 0.14em;
    font-weight: 700;
    color: var(--accent);
    background: rgba(255,255,255,0.08);
    border: 1px solid rgba(255,255,255,0.22);
    margin-bottom: 10px;
  }
  .headline {
    font-size: clamp(18px, 6.4vw, 32px);
    line-height: 1.12;
    font-weight: 700;
    letter-spacing: -0.02em;
    color: #F5F7FC;
    text-shadow: 0 2px 18px rgba(10,12,18,0.55);
  }
  .subtitle {
    margin-top: 8px;
    font-size: clamp(11px, 3.3vw, 15px);
    line-height: 1.38;
    color: #C2C9DA;
  }
  .accent-bar {
    margin: 12px auto 0;
    width: 48px;
    height: 3px;
    border-radius: 999px;
    background: linear-gradient(90deg, var(--accent), #CBB8FF, #A8F0D1);
  }
  .subtitle-overlay {
    position: absolute;
    left: 14px;
    right: 14px;
    bottom: 28px;
    z-index: 4;
    text-align: center;
    pointer-events: none;
    opacity: 0;
    transition: opacity 0.16s ease;
  }
  .subtitle-overlay span {
    display: inline-block;
    padding: 5px 12px;
    border-radius: 12px;
    font-size: clamp(11px, 3.3vw, 15px);
    font-weight: 600;
    color: #F5F7FC;
    background: rgba(10,12,18,0.72);
    border: 1px solid rgba(255,255,255,0.22);
    text-shadow: 0 1px 4px rgba(0,0,0,0.65);
  }
  .hud {
    position: absolute;
    left: 10px;
    right: 10px;
    bottom: 8px;
    z-index: 5;
    display: flex;
    justify-content: space-between;
    font-size: 9px;
    letter-spacing: 0.08em;
    color: rgba(245,247,252,0.72);
    font-family: ui-monospace, SFMono-Regular, monospace;
  }
  .track {
    position: absolute;
    left: 0; right: 0; bottom: 0;
    height: 3px;
    background: rgba(255,255,255,0.12);
    z-index: 6;
  }
  .track-fill {
    height: 100%;
    width: 0%;
    background: linear-gradient(90deg, #9BE8F5, #CBB8FF, #A8F0D1);
  }
</style>
</head>
<body>
  <div id="root" data-composition-id="$safeRootId" data-start="0" data-duration="${fmt(total)}" data-width="${composition.aspect.width}" data-height="${composition.aspect.height}" data-fps="${composition.fps}">
    <canvas id="orb3d"></canvas>
    $audioTag
    $narrationTag
    $sceneHtml
    <div id="subtitle-bar" class="subtitle-overlay"><span id="subtitle-text"></span></div>
    <div class="hud">
      <span id="hud-mode">HYPERFRAMES · ${composition.aspect.width}×${composition.aspect.height}</span>
      <span id="hud-time">0.0s / ${fmt(total)}s</span>
    </div>
    <div class="track"><div id="track-fill" class="track-fill"></div></div>
  </div>

<script>
(function () {
  var scenes = $sceneMetaJson;
  var subtitles = $subtitlesJson;
  var total = ${fmt(total)};
  var hudTime = document.getElementById('hud-time');
  var trackFill = document.getElementById('track-fill');
  var subtitleBar = document.getElementById('subtitle-bar');
  var subtitleText = document.getElementById('subtitle-text');
  var orbCanvas = document.getElementById('orb3d');
  var currentTime = 0;
  var playing = true;
  var pausedByHost = false;
  var rafId = null;
  var lastTs = performance.now();

  // Optional deterministic WebGL 2 backdrop synced to timeline time `t`
  var gl = null, prog = null, quadBuf = null, uTime = null;
  if (${composition.includeThreeJsBackdrop}) {
    try {
      gl = orbCanvas.getContext('webgl2', { alpha: true, antialias: true, powerPreference: 'low-power' });
      if (gl) {
        var vs = '#version 300 es\nin vec2 p; out vec2 v; void main(){ v=p; gl_Position=vec4(p,0.0,1.0);}';
        var fs = '#version 300 es\nprecision mediump float; in vec2 v; uniform float uT; out vec4 o;' +
          'void main(){ vec2 q=v*vec2(1.0,1.15); float r=length(q);' +
          'float ring=smoothstep(0.06,0.0,abs(r-0.68-0.03*sin(uT*0.9)));' +
          'vec3 c=mix(vec3(0.61,0.91,0.96),vec3(0.80,0.72,1.0),0.5+0.5*sin(atan(q.y,q.x)+uT*0.7));' +
          'c=mix(c,vec3(0.66,0.94,0.82),0.38+0.3*cos(atan(q.y,q.x)-uT*0.5));' +
          'float orb=smoothstep(0.54,0.48,r);' +
          'vec3 body=mix(vec3(0.92,0.95,1.0),c,smoothstep(0.0,0.52,r)*0.75);' +
          'float glow=exp(-r*r*3.2)*0.22;' +
          'vec3 col=body*orb*0.32 + c*(ring*0.42 + glow);' +
          'float a=clamp(orb*0.34 + ring*0.48 + glow, 0.0, 0.72);' +
          'o=vec4(col, a); }';
        function sh(t, s){ var x=gl.createShader(t); gl.shaderSource(x,s); gl.compileShader(x); return gl.getShaderParameter(x,gl.COMPILE_STATUS)?x:null; }
        var sv=sh(gl.VERTEX_SHADER,vs), sf=sh(gl.FRAGMENT_SHADER,fs);
        if (sv && sf) {
          prog=gl.createProgram(); gl.attachShader(prog,sv); gl.attachShader(prog,sf); gl.linkProgram(prog);
          if (gl.getProgramParameter(prog,gl.LINK_STATUS)) {
            quadBuf=gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER,quadBuf);
            gl.bufferData(gl.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,-1,1,1,1]),gl.STATIC_DRAW);
            uTime=gl.getUniformLocation(prog,'uT');
          } else { prog=null; }
        }
      }
    } catch (e) { gl = null; }
  }

  function renderOrb(t, visible) {
    if (!gl || !prog) return;
    orbCanvas.style.opacity = visible ? '0.92' : '0';
    if (!visible) return;
    var dpr = Math.min(window.devicePixelRatio || 1, 1.5);
    var w = Math.max(1, Math.floor(orbCanvas.clientWidth * dpr));
    var h = Math.max(1, Math.floor(orbCanvas.clientHeight * dpr));
    if (orbCanvas.width !== w || orbCanvas.height !== h) {
      orbCanvas.width = w; orbCanvas.height = h; gl.viewport(0, 0, w, h);
    }
    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT);
    gl.useProgram(prog);
    gl.uniform1f(uTime, t);
    gl.bindBuffer(gl.ARRAY_BUFFER, quadBuf);
    var loc = gl.getAttribLocation(prog, 'p');
    gl.enableVertexAttribArray(loc);
    gl.vertexAttribPointer(loc, 2, gl.FLOAT, false, 0, 0);
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
  }

  function applyTimeline(sec) {
    var t = ((sec % total) + total) % total;
    currentTime = t;
    var showOrb = false;
    for (var i = 0; i < scenes.length; i++) {
      var s = scenes[i];
      var el = document.getElementById('scene-' + s.id);
      if (!el) continue;
      var local = t - s.start;
      var active = local >= 0 && local < s.duration;
      if (active) {
        if (s.orb) showOrb = true;
        var p = local / s.duration;
        var fadeIn = Math.min(1, local / 0.45);
        var fadeOut = Math.min(1, (s.duration - local) / 0.40);
        var op = Math.max(0, Math.min(fadeIn, fadeOut));
        var tx = 0, ty = 0, sc = 1;
        if (s.transition === 'slide-up') {
          ty = (1 - fadeIn) * 24 - (1 - fadeOut) * 14;
        } else if (s.transition === 'zoom-soft') {
          sc = 0.94 + 0.08 * p;
        } else if (s.transition === 'iris-glow') {
          sc = 0.96 + 0.04 * Math.sin(p * Math.PI);
        }
        el.style.opacity = op.toFixed(3);
        el.style.transform = 'translate3d(' + tx + 'px,' + ty.toFixed(1) + 'px,0) scale(' + sc.toFixed(3) + ')';
      } else {
        el.style.opacity = '0';
      }
    }
    renderOrb(t, showOrb);
    var activeSub = '';
    for (var j = 0; j < subtitles.length; j++) {
      var c = subtitles[j];
      if (t >= c.start && t <= c.end) { activeSub = c.text; break; }
    }
    if (subtitleBar && subtitleText) {
      subtitleText.textContent = activeSub;
      subtitleBar.style.opacity = activeSub ? '1' : '0';
    }
    hudTime.textContent = t.toFixed(1) + 's / ' + total.toFixed(1) + 's';
    trackFill.style.width = ((t / total) * 100).toFixed(2) + '%';
  }

  function tick(now) {
    if (!playing || pausedByHost) { rafId = null; return; }
    var dt = Math.min((now - lastTs) * 0.001, 0.05);
    lastTs = now;
    applyTimeline(currentTime + dt);
    rafId = requestAnimationFrame(tick);
  }

  // Official HyperFrames seekable timeline contract
  window.__timelines = window.__timelines || {};
  window.__timelines.root = {
    duration: total,
    seek: function (sec) { applyTimeline(sec); },
    play: function () {
      playing = true;
      if (!pausedByHost && rafId === null) { lastTs = performance.now(); rafId = requestAnimationFrame(tick); }
    },
    pause: function () {
      playing = false;
      if (rafId !== null) { cancelAnimationFrame(rafId); rafId = null; }
    },
    isPlaying: function () { return playing && !pausedByHost; }
  };

  window.__hfSetHostPaused = function (p) {
    pausedByHost = !!p;
    if (pausedByHost) {
      if (rafId !== null) { cancelAnimationFrame(rafId); rafId = null; }
    } else if (playing && rafId === null) {
      lastTs = performance.now();
      rafId = requestAnimationFrame(tick);
    }
  };

  document.addEventListener('visibilitychange', function () {
    window.__hfSetHostPaused(document.hidden);
  });

  applyTimeline(0);
  rafId = requestAnimationFrame(tick);
})();
</script>
</body>
</html>"""
    }

    fun escapeJsString(raw: String): String = buildString(raw.length + 12) {
        raw.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\'' -> append("\\'")
                '<' -> append("\\u003C")
                '>' -> append("\\u003E")
                '&' -> append("\\u0026")
                '\n' -> append(" ")
                '\r' -> append("")
                else -> append(ch)
            }
        }
    }

    private fun fmt(value: Float): String = String.format(Locale.US, "%.1f", value)
}
