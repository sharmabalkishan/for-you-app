package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.MapLoadPolicy
import com.example.core.MapLoadStatus
import kotlinx.coroutines.delay

// Non-personalized public basemap. No coordinates, friend IDs, GPS permission,
// geolocation, JavaScript bridge, or location-sharing writes are used.
private const val MAP_EMBED="https://www.openstreetmap.org/export/embed.html?bbox=-170%2C-60%2C170%2C75&layer=mapnik"
private const val MAP_WEB="https://www.openstreetmap.org/#map=2/20/0"

@Composable internal fun FriendsMapScreen(onBack:()->Unit){
    BackHandler(onBack=onBack)
    val context=LocalContext.current
    var generation by remember{mutableIntStateOf(0)}
    var browserFailed by remember{mutableStateOf(false)}
    fun openMap(){
        browserFailed=false
        try{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(MAP_WEB)))}catch(_:Exception){browserFailed=true}
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()){
        Row(Modifier.fillMaxWidth().height(56.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back to inbox")}
            Text("Map",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
            IconButton(onClick={generation++}){Icon(Icons.Filled.Refresh,"Reload map")}
        }
        Text("Location off · No friend locations shared",modifier=Modifier.padding(horizontal=16.dp,vertical=8.dp),style=MaterialTheme.typography.bodySmall)
        key(generation){
            var status by remember{mutableStateOf(MapLoadStatus.LOADING)}
            var active by remember{mutableStateOf(true)}
            val web=remember {
                WebView(context).apply {
                    settings.javaScriptEnabled=true // official interactive basemap
                    settings.allowFileAccess=false
                    settings.allowContentAccess=false
                    settings.setGeolocationEnabled(false)
                    settings.mixedContentMode=android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.setSupportMultipleWindows(false)
                    settings.javaScriptCanOpenWindowsAutomatically=false
                    webViewClient=object:WebViewClient(){
                        override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
                            val uri=request.url
                            return !(uri.scheme=="https"&&uri.host=="www.openstreetmap.org"&&uri.path=="/export/embed.html")
                        }
                        override fun onPageFinished(view:WebView,url:String){
                            if(active&&url.startsWith(MAP_EMBED.substringBefore("?")))status=MapLoadPolicy.finished(status)
                        }
                        override fun onReceivedError(view:WebView,request:WebResourceRequest,error:WebResourceError){
                            if(active&&request.isForMainFrame)status=MapLoadPolicy.failed(status)
                        }
                        override fun onReceivedHttpError(view:WebView,request:WebResourceRequest,errorResponse:WebResourceResponse){
                            if(active&&request.isForMainFrame)status=MapLoadPolicy.failed(status)
                        }
                    }
                }
            }
            DisposableEffect(web){
                active=true
                web.loadUrl(MAP_EMBED)
                onDispose{active=false;web.stopLoading();web.destroy()}
            }
            LaunchedEffect(web){
                delay(MapLoadPolicy.TIMEOUT_MS)
                if(active){status=MapLoadPolicy.timeout(status);if(status==MapLoadStatus.FAILED)web.stopLoading()}
            }
            Box(Modifier.weight(1f).fillMaxWidth().testTag("friends_map_view")){
                AndroidView(factory={web},modifier=Modifier.fillMaxSize())
                if(status==MapLoadStatus.LOADING)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(status==MapLoadStatus.FAILED)Surface(Modifier.fillMaxSize()){
                    Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text("Map could not load. Check your connection.")
                        Button(onClick={generation++}){Text("Reload map")}
                        OutlinedButton(onClick=::openMap){Text("Open in browser")}
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
            Text("© OpenStreetMap contributors",style=MaterialTheme.typography.labelSmall,modifier=Modifier.weight(1f))
            TextButton(onClick=::openMap){Text("Open map")}
        }
        Text("Public map tiles are loaded from OpenStreetMap. Your GPS location is not requested.",Modifier.padding(horizontal=12.dp,vertical=4.dp),style=MaterialTheme.typography.labelSmall)
        if(browserFailed)Text("No browser available.",Modifier.padding(12.dp))
    }
}
