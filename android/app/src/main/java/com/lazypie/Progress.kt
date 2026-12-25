package com.lazypie

/** XP needed for each My Kite option. Unlocks are milestones of total XP earned; XP is never spent. */
object Unlocks {
    const val KITE=0
    const val LINE=1
    const val TAIL=2
    const val COLOR=3
    // In display order: Classic, Fighter, Patang, Guddi, Tukkal / Light, Standard, Strong /
    // None, Short, Long, Ribbons / Original, Teal, Pink, Blue, Gold, Orange, Green, Purple.
    private val costs=arrayOf(
        intArrayOf(0,2500,3500,6000,12000),
        intArrayOf(0,0,5000),
        intArrayOf(0,0,1000,3000),
        intArrayOf(0,0,500,1500,4000,7000,10000,15000))

    @JvmStatic fun count(category:Int)=costs[category].size
    @JvmStatic fun cost(category:Int,index:Int)=costs[category][index]

    /** Options whose requirement was reached by going from [before] to [after] XP, cheapest first. */
    @JvmStatic fun crossed(before:Int,after:Int):List<IntArray>{
        val found=ArrayList<IntArray>()
        for(category in costs.indices)for(index in costs[category].indices){
            val xp=costs[category][index]
            if(xp in (before+1)..after)found.add(intArrayOf(category,index,xp))
        }
        return found.sortedBy{it[2]}
    }

    /** The cheapest option still locked at [xp], as (category, index, cost), or null. */
    @JvmStatic fun next(xp:Int):IntArray?{
        var best:IntArray?=null
        for(category in costs.indices)for(index in costs[category].indices){
            val cost=costs[category][index]
            if(cost>xp&&(best==null||cost<best[2]))best=intArrayOf(category,index,cost)
        }
        return best
    }
}

/**
 * What happened in one finished round, as needed by daily challenges. A tournament match or a
 * Sky Festival is a battle for cuts and catches, but it does not clear a Kite Battle level.
 */
class RoundResult @JvmOverloads constructor(val battle:Boolean,val duel:Boolean,val gate:Boolean,val won:Boolean,
                  val cuts:Int,val catches:Int,val lost:Int,val seconds:Int,val fighter:Boolean,
                  val tournament:Boolean=false,val festival:Boolean=false)

class Challenge(val type:Int,val target:Int,val reward:Int)

/** Three challenges per local calendar day, generated from the date so no server is needed. */
object Daily {
    const val CUT=0
    const val CATCH=1
    const val CLEAR=2
    const val PERFECT=3
    const val GATE=4
    const val FAST_GATE=5
    const val AIR=6
    const val FIGHTER=7
    /** Seconds allowed for the [FAST_GATE] challenge. */
    const val FAST_SECONDS=45
    private val battleTypes=setOf(CUT,CATCH,CLEAR,PERFECT,FIGHTER)

    /** [day] is yyyymmdd. Fighter challenges appear only once the Fighter kite is unlocked. */
    @JvmStatic fun forDay(day:Int,fighter:Boolean):List<Challenge>{
        val rng=java.util.Random(day*2654435761L+97L)
        val pool=mutableListOf(CUT,CATCH,CLEAR,PERFECT,GATE,FAST_GATE,AIR)
        if(fighter)pool.add(FIGHTER)
        java.util.Collections.shuffle(pool,rng)
        val picked=pool.take(3).toMutableList()
        // Every day includes at least one Kite Battle challenge.
        if(picked.none{it in battleTypes})picked[2]=CUT
        return picked.map{type->
            when(type){
                CUT->Challenge(CUT,6+rng.nextInt(7),250)
                CATCH->Challenge(CATCH,3+rng.nextInt(4),250)
                CLEAR->Challenge(CLEAR,2+rng.nextInt(2),300)
                PERFECT->Challenge(PERFECT,1,400)
                GATE->Challenge(GATE,1+rng.nextInt(2),200)
                FAST_GATE->Challenge(FAST_GATE,1,350)
                AIR->Challenge(AIR,(5+rng.nextInt(6))*60,200)
                else->Challenge(FIGHTER,4+rng.nextInt(5),300)
            }
        }
    }

    /** New progress value for [challenge] after [round], starting from [progress]. */
    @JvmStatic fun advance(challenge:Challenge,progress:Int,round:RoundResult):Int{
        val gain=when(challenge.type){
            CUT->if(round.battle||round.duel)round.cuts else 0
            CATCH->if(round.battle)round.catches else 0
            CLEAR->if(round.battle&&round.won&&!round.tournament&&!round.festival)1 else 0
            PERFECT->if(round.battle&&round.won&&round.lost==0&&!round.tournament&&!round.festival)1 else 0
            GATE->if(round.gate)1 else 0
            FAST_GATE->if(round.gate&&round.seconds<=FAST_SECONDS)1 else 0
            AIR->round.seconds
            FIGHTER->if((round.battle||round.duel)&&round.fighter)round.cuts else 0
            else->0
        }
        return (progress+gain).coerceAtMost(challenge.target)
    }

    @JvmStatic fun encode(list:List<Challenge>)=list.joinToString(";"){"${it.type}:${it.target}:${it.reward}"}

    @JvmStatic fun decode(text:String):List<Challenge>?{
        val parts=text.split(';')
        if(parts.size!=3)return null
        val list=parts.map{part->
            val f=part.split(':')
            if(f.size!=3)return null
            val type=f[0].toIntOrNull()?:return null
            val target=f[1].toIntOrNull()?:return null
            val reward=f[2].toIntOrNull()?:return null
            if(type !in CUT..FIGHTER||target<=0||reward<0)return null
            Challenge(type,target,reward)
        }
        return list
    }
}
