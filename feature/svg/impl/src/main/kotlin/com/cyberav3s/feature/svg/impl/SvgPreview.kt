package com.cyberav3s.feature.svg.impl

import android.annotation.SuppressLint
import android.graphics.Color
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.detectTransformGestures
import kotlinx.coroutines.isActive

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SvgPreview(
    svg: String,
    animated: Boolean,
    durationSeconds: Float,
    playing: Boolean,
    speed: Float,
    onZoom: (Int) -> Unit,
    onProgress: (Float) -> Unit,
    seekTo: Float?,
    modifier: Modifier = Modifier,
) {
    val html = remember(svg) { page(svg, durationSeconds) }
    val baseScale = remember { floatArrayOf(0f) }
    val viewRef = remember { arrayOfNulls<WebView>(1) }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(Color.TRANSPARENT)
                settings.apply {
                    javaScriptEnabled = true
                    blockNetworkLoads = true
                    allowFileAccess = false
                    allowContentAccess = false
                    setSupportZoom(true); builtInZoomControls = true; displayZoomControls = false
                    useWideViewPort = true; loadWithOverviewMode = true
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest) = true
                    override fun onScaleChanged(view: WebView, oldScale: Float, newScale: Float) {
                        if (baseScale[0] == 0f) baseScale[0] = oldScale
                        onZoom((newScale / baseScale[0] * 100).toInt())
                    }
                }
                loadDataWithBaseURL("about:blank", html, "text/html", "utf-8", null)
                tag = html
                viewRef[0] = this
            }
        },
        update = { v ->
            if (v.tag != html) { v.tag = html; v.loadDataWithBaseURL("about:blank", html, "text/html", "utf-8", null) }
            v.evaluateJavascript("window.filesCtl && filesCtl.set(${playing}, ${speed});", null)
        },
        onRelease = { v -> viewRef[0] = null; v.stopLoading(); v.destroy() },
    )
    LaunchedEffect(seekTo) { seekTo?.let { viewRef[0]?.evaluateJavascript("window.filesCtl && filesCtl.seek($it);", null) } }
    if (animated) LaunchedEffect(Unit) {
        while (isActive) {
            viewRef[0]?.evaluateJavascript("window.filesCtl ? filesCtl.progress() : 0") { v -> v?.toFloatOrNull()?.let(onProgress) }
            delay(200)
        }
    }
}

private fun jsString(s: String): String = buildString(s.length + 16) {
    append('"')
    for (c in s) when (c) {
        '\\' -> append("\\\\"); '"' -> append("\\\""); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
        '<' -> append("\\u003c"); '>' -> append("\\u003e"); '\u2028' -> append("\\u2028"); '\u2029' -> append("\\u2029")
        else -> append(c)
    }
    append('"')
}

private fun page(svg: String, dur: Float) = """<!doctype html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=8">
<style>html,body{margin:0;height:100%;background:transparent}body{display:flex;align-items:center;justify-content:center}
#stage>svg{width:85vw;height:70vh;max-width:85vw;max-height:70vh}</style></head><body><div id="stage"></div>
<script>
(function(){
  var src=${jsString(svg)};
  var stage=document.getElementById('stage');
  stage.innerHTML=src;
  var root=stage.querySelector('svg');
  if(!root){
    var doc=new DOMParser().parseFromString(src,'image/svg+xml');
    var el=doc.documentElement;
    if(el && el.nodeName!=='parsererror' && !doc.getElementsByTagName('parsererror').length){
      stage.innerHTML=''; root=document.importNode(el,true); stage.appendChild(root);
    }
  }
  var svg=root; if(!svg) return;
  var vb=svg.getAttribute('viewBox');
  if(!vb){
    var w=parseFloat(svg.getAttribute('width')), h=parseFloat(svg.getAttribute('height'));
    if(w>0 && h>0) svg.setAttribute('viewBox','0 0 '+w+' '+h);
    else { try { var b=svg.getBBox(); if(b.width>0 && b.height>0) svg.setAttribute('viewBox',b.x+' '+b.y+' '+b.width+' '+b.height); } catch(e){} }
  }
  svg.removeAttribute('width'); svg.removeAttribute('height');
  if(!svg.getAttribute('preserveAspectRatio')) svg.setAttribute('preserveAspectRatio','xMidYMid meet');
  var dur=${if (dur > 0f) dur else 0}, t=0, rate=1, playing=true, last=performance.now();
  var smil = typeof svg.pauseAnimations==='function' && svg.querySelector('animate,animateTransform,animateMotion,set');
  if (smil) svg.pauseAnimations();
  function css(){ return document.getAnimations ? document.getAnimations() : []; }
  function tick(now){
    var dt=(now-last)/1000; last=now;
    if(playing){ t+=dt*rate; if(smil) svg.setCurrentTime(dur>0? t%dur : t); }
    requestAnimationFrame(tick);
  }
  requestAnimationFrame(tick);
  window.filesCtl={
    set:function(p,r){ playing=p; rate=r; css().forEach(function(a){ a.playbackRate=r; if(p) a.play(); else a.pause(); }); },
    seek:function(f){ if(dur>0){ t=f*dur; if(smil) svg.setCurrentTime(t); }
      css().forEach(function(a){ var d=a.effect&&a.effect.getTiming().duration; if(typeof d==='number') a.currentTime=f*d; }); },
    progress:function(){ if(dur>0) return (t%dur)/dur;
      var a=css()[0]; if(a&&a.effect){ var d=a.effect.getTiming().duration; if(typeof d==='number'&&d>0) return ((a.currentTime||0)%d)/d; } return 0; }
  };
})();
</script></body></html>"""

@Composable
internal fun StaticSvgPreview(svg: String, onZoom: (Int) -> Unit, onFailed: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        val maxW = constraints.maxWidth.coerceAtLeast(1)
        val maxH = constraints.maxHeight.coerceAtLeast(1)
        val bitmap by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, svg, maxW, maxH) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                runCatching { renderSvg(svg, (maxW * 0.86f).toInt(), (maxH * 0.8f).toInt()) }.getOrNull()
            }
            if (value == null) onFailed()
        }
        var scale by androidx.compose.runtime.remember(svg) { androidx.compose.runtime.mutableFloatStateOf(1f) }
        var offset by androidx.compose.runtime.remember(svg) { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        bitmap?.let { b ->
            val image = remember(b) { b.asImageBitmapCompat() }
            androidx.compose.foundation.Image(
                image, null,
                Modifier
                    .pointerInputTransform(svg) { pan, zoom ->
                        scale = (scale * zoom).coerceIn(1f, 8f)
                        offset = if (scale <= 1.01f) androidx.compose.ui.geometry.Offset.Zero else offset + pan
                        onZoom((scale * 100).toInt())
                    }
                    .androidxGraphicsLayer(scale, offset),
            )
        }
    }
}

private fun android.graphics.Bitmap.asImageBitmapCompat(): androidx.compose.ui.graphics.ImageBitmap = asImageBitmap()

private fun Modifier.pointerInputTransform(key: Any, onTransform: (androidx.compose.ui.geometry.Offset, Float) -> Unit): Modifier =
    this.then(Modifier.pointerInput(key) {
        detectTransformGestures { _, pan, zoom, _ -> onTransform(pan, zoom) }
    })

private fun Modifier.androidxGraphicsLayer(scale: Float, offset: androidx.compose.ui.geometry.Offset): Modifier =
    this.then(Modifier.graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y })

internal fun renderSvg(text: String, maxW: Int, maxH: Int): android.graphics.Bitmap {
    val svg = com.caverock.androidsvg.SVG.getFromString(text)
    var vb = svg.documentViewBox
    val dw = svg.documentWidth; val dh = svg.documentHeight
    if (vb == null && dw > 0 && dh > 0) { svg.setDocumentViewBox(0f, 0f, dw, dh); vb = svg.documentViewBox }
    val aspect = when {
        vb != null && vb.height() > 0 -> vb.width() / vb.height()
        dw > 0 && dh > 0 -> dw / dh
        else -> 1f
    }
    val cap = 2048
    var w = maxW.coerceIn(1, cap).toFloat(); var h = w / aspect
    if (h > maxH.coerceIn(1, cap)) { h = maxH.coerceIn(1, cap).toFloat(); w = h * aspect }
    val bw = w.toInt().coerceAtLeast(1); val bh = h.toInt().coerceAtLeast(1)
    svg.setDocumentWidth("100%"); svg.setDocumentHeight("100%")
    val bmp = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888)
    svg.renderToCanvas(android.graphics.Canvas(bmp), android.graphics.RectF(0f, 0f, bw.toFloat(), bh.toFloat()))
    return bmp
}
