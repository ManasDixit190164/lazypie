package com.lazypie

/**
 * A named computer flyer in the tournament. Each style changes how often the rival attacks,
 * dodges and fights back, how fast it flies, how strong its line is and how quickly it cuts.
 */
class Flyer(
    @JvmField val name:String,
    @JvmField val style:Int,
    @JvmField val round:Int,
    @JvmField val season:Int,
    @JvmField val scene:Scene,
    @JvmField val design:Int,
    /** Chance per second of starting an attack while rested. */
    @JvmField val attack:Float,
    /** Chance of slipping away when the player crosses its line. */
    @JvmField val dodge:Float,
    /** Chance of turning to fight when crossed. */
    @JvmField val fight:Float,
    @JvmField val pace:Float,
    /** Cut strength the player needs. */
    @JvmField val strength:Float,
    /** Seconds of rubbing before this flyer cuts the player's line. */
    @JvmField val bite:Float,
    /** Average seconds between attacks. */
    @JvmField val rest:Float,
    /** Seconds the lines must stay crossed before the player can cut. */
    @JvmField val lock:Float,
    /** Crosses low on the player's line, near the hand. */
    @JvmField val low:Boolean)

/** Six named rivals, one per round. Winning the final starts a harder season. */
object Tournament {
    const val ROUNDS=6
    /** Cuts needed to win a match. Each player has the same number of kites. */
    const val FIRST_TO=3
    const val CALM=0
    const val SNEAKY=1
    const val AGGRESSIVE=2
    const val DEFENSIVE=3
    const val FAST=4
    const val CHAMPION=5
    /** XP bonus for winning the final. */
    const val TITLE_XP=1000
    @JvmField val styleNames=arrayOf("Calm","Sneaky","Aggressive","Defensive","Fast","Champion")
    @JvmField val styleNotes=arrayOf(
        "Flies steady and rarely attacks",
        "Crosses low, close to your hand",
        "Attacks again and again",
        "Dodges often and flies a strong line",
        "Turns fast and slips away",
        "Strong line, fast and fearless")
    private val names=arrayOf("Rohan","Meera","Kabir","Anjali","Vikram","Ustad Salim")
    private val homes=intArrayOf(Places.DELHI,Places.VARANASI,Places.JAIPUR,Places.JODHPUR,Places.DELHI,Places.JAIPUR)
    private val times=intArrayOf(Daylight.MORNING,Daylight.DAY,Daylight.EVENING,Daylight.DAY,Daylight.EVENING,Daylight.NIGHT)
    private val weathers=intArrayOf(Weather.CLEAR,Weather.CLOUDY,Weather.WINDY,Weather.CLEAR,Weather.RAIN,Weather.WINDY)
    private val designs=intArrayOf(3,4,2,6,7,5)

    @JvmStatic fun name(round:Int)=names[round.coerceIn(0,ROUNDS-1)]
    @JvmStatic fun roundName(round:Int)=if(round>=ROUNDS-1)"Final" else "Round ${round+1}"

    @JvmStatic fun flyer(round:Int,season:Int):Flyer{
        val r=round.coerceIn(0,ROUNDS-1)
        val s=season.coerceAtLeast(1)
        // Later seasons keep each rival's home city but change the hour and the weather.
        val shift=(s-1)*2
        val scene=Scene(homes[r],times[(r+shift)%ROUNDS],weathers[(r+shift)%ROUNDS])
        val harder=(s-1).toFloat()
        var attack=0f;var dodge=0f;var fight=0f;var pace=0f;var strength=0f;var bite=0f;var rest=0f
        when(r){
            CALM->{attack=.10f;dodge=.25f;fight=.10f;pace=.85f;strength=.22f;bite=3f;rest=5.5f}
            SNEAKY->{attack=.20f;dodge=.55f;fight=.20f;pace=1f;strength=.25f;bite=2.6f;rest=4f}
            AGGRESSIVE->{attack=.42f;dodge=.15f;fight=.55f;pace=1.1f;strength=.24f;bite=2.2f;rest=2.2f}
            DEFENSIVE->{attack=.13f;dodge=.70f;fight=.15f;pace=1f;strength=.33f;bite=2.8f;rest=5f}
            FAST->{attack=.26f;dodge=.50f;fight=.30f;pace=1.4f;strength=.27f;bite=2.4f;rest=3.2f}
            else->{attack=.34f;dodge=.58f;fight=.45f;pace=1.3f;strength=.32f;bite=2f;rest=2.8f}
        }
        return Flyer(names[r],r,r,s,scene,designs[r],
            attack=(attack*(1f+.15f*harder)).coerceAtMost(.8f),
            dodge=(dodge+.04f*harder).coerceAtMost(.85f),
            fight=(fight+.04f*harder).coerceAtMost(.7f),
            pace=(pace+.05f*harder).coerceAtMost(1.6f),
            strength=(strength+.02f*harder).coerceAtMost(.40f),
            bite=(bite*(1f-.08f*harder)).coerceAtLeast(1.4f),
            rest=(rest*(1f-.08f*harder)).coerceAtLeast(1.6f),
            lock=(.45f+.05f*r+.05f*harder).coerceAtMost(.85f),
            low=r==SNEAKY||r==CHAMPION)
    }

    /** XP for winning the match in [round] of [season]. */
    @JvmStatic fun winXp(round:Int,season:Int)=250+75*round+100*(season.coerceAtLeast(1)-1)

    /** The ladder after a match: (season, round). A loss keeps the same match; the final starts a new season. */
    @JvmStatic fun after(season:Int,round:Int,won:Boolean):IntArray=when{
        !won->intArrayOf(season,round)
        round>=ROUNDS-1->intArrayOf(season+1,0)
        else->intArrayOf(season,round+1)
    }
}
