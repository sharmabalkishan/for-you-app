package com.example.core

data class PhotoEditSpec(val rotation:Int=0,val ratio:Int=0,val tone:Int=0,val brightness:Float=0f,val contrast:Float=1f,val saturation:Float=1f)
object PhotoEditPolicy {
    val ratios=listOf(0f,1f,.8f,16f/9f)
    fun crop(width:Int,height:Int,ratio:Int):Pair<Int,Int>{
        require(width>0&&height>0&&ratio in ratios.indices)
        val r=ratios[ratio]
        if(r==0f)return width to height
        return if(width.toFloat()/height>r) ((height*r).toInt().coerceIn(1,width)) to height
            else width to ((width/r).toInt().coerceIn(1,height))
    }
    fun normalized(spec:PhotoEditSpec)=spec.copy(rotation=((spec.rotation%360)+360)%360,ratio=spec.ratio.coerceIn(0,3),tone=spec.tone.coerceIn(0,3),
        brightness=spec.brightness.coerceIn(-.35f,.35f),contrast=spec.contrast.coerceIn(.6f,1.5f),saturation=spec.saturation.coerceIn(0f,1.6f))
}
