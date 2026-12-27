package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Base64
import com.example.core.PhotoEditSpec
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoEditRendererTest {
    private fun input():String{
        val b=Bitmap.createBitmap(160,80,Bitmap.Config.ARGB_8888)
        return try{
            val c=Canvas(b);val p=Paint()
            p.color=Color.RED;c.drawRect(0f,0f,80f,80f,p)
            p.color=Color.BLUE;c.drawRect(80f,0f,160f,80f,p)
            val out=ByteArrayOutputStream()
            assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out))
            "data:image/png;base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)
        }finally{b.recycle()}
    }
    private fun decode(data:String):Bitmap{
        assertTrue(data.startsWith("data:image/jpeg;base64,"))
        assertTrue(data.length<=300000)
        val bytes=Base64.decode(data.substringAfter(','),Base64.DEFAULT)
        return BitmapFactory.decodeByteArray(bytes,0,bytes.size)?:error("Invalid export")
    }
    @Test fun mirrorChangesActualExportedPixels(){
        val b=decode(renderPhoto(input(),PhotoEditSpec(flipHorizontal=true)))
        try{
            assertEquals(160,b.width);assertEquals(80,b.height)
            val left=b.getPixel(20,40);val right=b.getPixel(140,40)
            assertTrue(Color.blue(left)>Color.red(left))
            assertTrue(Color.red(right)>Color.blue(right))
        }finally{b.recycle()}
    }
    @Test fun portraitCropAndEdgeSelectionChangeExport(){
        val b=decode(renderPhoto(input(),PhotoEditSpec(ratio=4,cropZoom=2f,cropX=1f)))
        try{
            assertEquals(23,b.width);assertEquals(40,b.height)
            val pixel=b.getPixel(b.width/2,b.height/2)
            assertTrue(Color.blue(pixel)>Color.red(pixel))
        }finally{b.recycle()}
    }
}
