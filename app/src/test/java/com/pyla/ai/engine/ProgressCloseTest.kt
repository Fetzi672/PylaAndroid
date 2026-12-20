package com.pyla.ai.engine

import org.junit.Assert.*
import org.junit.Test

class ProgressCloseTest {
    @Test fun onlyWhiteCrossOnRedWithMatchingDialog() {
        val rgb = ByteArray(640*360*3)
        fun fill(x:Int,y:Int,w:Int,h:Int,r:Int,g:Int,b:Int) {
            for(j in y until y+h) for(i in x until x+w) {
                val k=(j*640+i)*3
                rgb[k]=r.toByte(); rgb[k+1]=g.toByte(); rgb[k+2]=b.toByte()
            }
        }
        fill(70,20,500,310,88,0,120)
        fill(538,23,36,23,234,50,45)
        fill(169,215,302,18,255,255,255)
        fill(260,295,119,30,0,110,250)
        assertFalse(ProgressClose.matches(rgb))
        for (x in listOf(552,560)) for (y in listOf(30,38)) fill(x-1,y-1,3,3,255,255,255)
        fill(554,32,5,5,255,255,255)
        assertTrue(ProgressClose.matches(rgb))
        fill(549,27,15,14,255,255,255)
        assertFalse(ProgressClose.matches(rgb))
        fill(538,23,36,23,20,50,230)
        assertFalse(ProgressClose.matches(rgb))
        assertFalse(ProgressClose.matches(ByteArray(0)))
    }
}
