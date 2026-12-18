package org.alter.game.model

object ArenaBounds {
    val active = java.lang.Boolean.getBoolean("runeclash")
    // Corner wings project over the water. Match frontier.mjs's tile-centre profile.
    fun courtyard(x:Int,z:Int,side:Int):Boolean {
        if(side !in 0..1)return false
        val u=if(side==0)x-2400 else 2399-x
        val v=if(side==0)3103-z else z-3104
        return u in 80..117 && v in 80..117 && u+v<=223 && kotlin.math.abs(u-v)<=31
    }
    fun courtyard(t:Tile,side:Int)=t.height==0 && courtyard(t.x,t.z,side)
    fun surface(x:Int,z:Int) = x in 2290..2509 && z in 2994..3213 || courtyard(x,z,0) || courtyard(x,z,1)
    fun allows(x:Int,z:Int) = surface(x,z) || (x in 2930..3149 && z in 9650..9869)
    fun allows(t:Tile) = t.height==0 && allows(t.x,t.z)
}
