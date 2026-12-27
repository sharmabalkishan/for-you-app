package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.model.ManagedVideoUpload
import com.example.core.ManagedResetResult
import com.example.ui.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

@Composable
fun ColumnScope.ManagedVideoStorageContent(vm:MainViewModel,uid:String){
    val scope=rememberCoroutineScope()
    var entries by remember(uid){mutableStateOf<List<ManagedVideoUpload>?>(null)}
    var error by remember{mutableStateOf("")}
    var retry by remember{mutableIntStateOf(0)}
    var confirm by remember{mutableStateOf<ManagedVideoUpload?>(null)}
    var busy by remember{mutableStateOf("")}
    LaunchedEffect(uid,retry){error="";try{vm.socialRepo.observeManagedVideoUploads(uid).collect{entries=it}}
        catch(e:CancellationException){throw e}catch(_:Exception){error="Storage status unavailable. Retry."}}
    if(error.isNotBlank()){Text(error,Modifier.padding(12.dp));TextButton(onClick={retry++}){Text("Retry")}}
    if(entries==null){if(error.isBlank())CircularProgressIndicator(Modifier.padding(20.dp));return}
    val list=entries.orEmpty()
    Text("${list.count{it.state=="active"}} published media records",Modifier.padding(12.dp))
    Text("Remove only incomplete uploads or cleanup records. Published clips and carousels are managed from their post menu.",Modifier.padding(horizontal=12.dp),style=MaterialTheme.typography.bodySmall)
    val pending=list.filter{it.state in setOf("draft","cancelling","deleting")}.sortedByDescending{it.createdAt?.seconds?:0}
    if(pending.isEmpty())Text("No incomplete uploads",Modifier.padding(16.dp))
    LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(12.dp)){
        items(pending,key={it.id}){item->Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){Text(if(item.state=="deleting")"Deleted media cleanup" else if(item.state=="cancelling")"Cancelled upload · cleanup after 3 min" else if(item.mediaKinds.isNotEmpty())"Unfinished carousel (${item.mediaKinds.size} items)" else "Unfinished video");Text(item.createdAt?.toDate()?.let{java.text.DateFormat.getDateTimeInstance().format(it)}.orEmpty(),style=MaterialTheme.typography.bodySmall)}
            TextButton(enabled=busy.isBlank(),onClick={confirm=item}){Text(if(busy==item.id)"Removing…" else "Remove")}
        }}
    }
    confirm?.let{item->AlertDialog(onDismissRequest={confirm=null},title={Text("Remove incomplete media?")},text={Text("This does not delete a published post.")},confirmButton={TextButton(onClick={confirm=null;busy=item.id;scope.launch{try{when(vm.socialRepo.abandonManagedVideo(item.id)){
                    ManagedResetResult.CLEARED->vm.showToast("Upload cleaned")
                    ManagedResetResult.CLEANUP_PENDING->vm.showToast("Draft locked. Retry cleanup after 3 minutes.")
                    ManagedResetResult.ALREADY_PUBLISHED->vm.showToast("Already published; not removed.")
                }}catch(e:CancellationException){throw e}catch(_:Exception){vm.showToast("Cleanup failed. Retry.")}finally{busy=""}}}){Text("Remove")}},dismissButton={TextButton(onClick={confirm=null}){Text("Cancel")}})}
}
