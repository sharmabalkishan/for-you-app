package com.example.core

import kotlin.math.roundToInt

data class PhotoEditSpec(
    val rotation:Int=0,val ratio:Int=0,val tone:Int=0,val brightness:Float=0f,
    val contrast:Float=1f,val saturation:Float=1f,val flipHorizontal:Boolean=false,
    val cropZoom:Float=1f,val cropX:Float=0f,val cropY:Float=0f,val temperature:Float=0f
)
data class PhotoCropWindow(val left:Int,val top:Int,val width:Int,val height:Int)

object PhotoEditPolicy {
    val ratios=listOf(0f,1f,.8f,16f/9f,9f/16f)
    fun crop(width:Int,height:Int,ratio:Int):Pair<Int,Int>{
        require(width>0&&height>0&&ratio in ratios.indices)
        val r=ratios[ratio]
        if(r==0f)return width to height
        return if(width.toFloat()/height>r) ((height*r).toInt().coerceIn(1,width)) to height
            else width to ((width/r).toInt().coerceIn(1,height))
    }
    private fun bounded(value:Float,minimum:Float,maximum:Float,fallback:Float):Float =
        if(value.isFinite())value.coerceIn(minimum,maximum) else fallback
    fun normalized(spec:PhotoEditSpec)=spec.copy(
        rotation=((spec.rotation%360)+360)%360,ratio=spec.ratio.coerceIn(0,ratios.lastIndex),tone=spec.tone.coerceIn(0,3),
        brightness=bounded(spec.brightness,-.35f,.35f,0f),contrast=bounded(spec.contrast,.6f,1.5f,1f),
        saturation=bounded(spec.saturation,0f,1.6f,1f),cropZoom=bounded(spec.cropZoom,1f,3f,1f),
        cropX=bounded(spec.cropX,-1f,1f,0f),cropY=bounded(spec.cropY,-1f,1f,0f),
        temperature=bounded(spec.temperature,-1f,1f,0f))
    /** Coordinates refer to the rotated, optionally mirrored image. -1 / +1 select opposite edges. */
    fun cropWindow(width:Int,height:Int,spec:PhotoEditSpec):PhotoCropWindow {
        val s=normalized(spec)
        val (baseW,baseH)=crop(width,height,s.ratio)
        val w=(baseW/s.cropZoom).roundToInt().coerceIn(1,width)
        val h=(baseH/s.cropZoom).roundToInt().coerceIn(1,height)
        val left=((width-w)*(s.cropX+1f)/2f).roundToInt().coerceIn(0,width-w)
        val top=((height-h)*(s.cropY+1f)/2f).roundToInt().coerceIn(0,height-h)
        return PhotoCropWindow(left,top,w,h)
    }
}
