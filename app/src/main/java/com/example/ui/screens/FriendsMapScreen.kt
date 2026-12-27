package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

// Public basemap, not a location tracker. No API key or GPS permission is requested.
private const val MAP_EMBED="https://www.openstreetmap.org/export/embed.html?bbox=-170%2C-60%2C170%2C75&layer=mapnik"
private const val MAP_WEB="https://www.openstreetmap.org/#map=2/20/0"

@Composable internal fun FriendsMapScreen(onBack:()->Unit){
    BackHandler(onBack=onBack)
    val context=LocalContext.current
    var failed by remember{mutableStateOf(false)}
    var loading by remember{mutableStateOf(true)}
    var generation by remember{mutableIntStateOf(0)}
    var browserFailed by remember{mutableStateOf(false)}
    fun openMap(){try{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(MAP_WEB)))}catch(_:Exception){browserFailed=true}}
    Column(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding()){
        Row(Modifier.fillMaxWidth().height(56.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back")}
            Text("Map",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
            IconButton(onClick={generation++},enabled=!loading){Icon(Icons.Filled.Refresh,"Reload map")}
        }
        Text("Location off · No friend locations shared",modifier=Modifier.padding(horizontal=16.dp,vertical=8.dp),style=MaterialTheme.typography.bodySmall)
        key(generation){
            val web=remember {
                WebView(context).apply {
                    settings.javaScriptEnabled=true // interactive official OSM embed only
                    settings.allowFileAccess=false
                    settings.allowContentAccess=false
                    settings.setGeolocationEnabled(false)
                    settings.mixedContentMode=android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.setSupportMultipleWindows(false)
                    webViewClient=object:WebViewClient(){
                        override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
                            val uri=request.url
                            return !(uri.scheme=="https"&&uri.host=="www.openstreetmap.org"&&uri.path=="/export/embed.html")
                        }
                        override fun onPageFinished(view:WebView,url:String){loading=false}
                        override fun onReceivedError(view:WebView,request:WebResourceRequest,error:WebResourceError){
                            if(request.isForMainFrame){failed=true;loading=false}
                        }
                    }
                }
            }
            DisposableEffect(web){
                failed=false;loading=true;web.loadUrl(MAP_EMBED)
                onDispose{web.stopLoading();web.destroy()}
            }
            Box(Modifier.weight(1f).fillMaxWidth().testTag("friends_map_view")){
                AndroidView(factory={web},modifier=Modifier.fillMaxSize())
                if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(failed)Surface(Modifier.fillMaxSize(),color=Color.White){
                    Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text("Map could not load. Check your connection.")
                        Button(onClick={generation++}){Text("Reload map")}
                        OutlinedButton(onClick=::openMap){Text("Open in browser")}
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Text("© OpenStreetMap contributors",style=MaterialTheme.typography.labelSmall,modifier=Modifier.weight(1f))
            TextButton(onClick=::openMap){Text("Open map")}
        }
        if(browserFailed)Text("No browser available.",Modifier.padding(12.dp))
    }
}
