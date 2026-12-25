package com.lazypie

import android.app.Activity
import android.app.AlertDialog
import android.net.*
import android.text.InputType
import android.widget.*
import java.net.*
import java.security.SecureRandom

internal class WifiRoom(private val host:Activity,private val joined:(LocalMatch)->Unit){
    private var waiting:LocalMatch?=null
    private var dialog:AlertDialog?=null
    private fun message(s:String)=Toast.makeText(host,s,Toast.LENGTH_LONG).show()
    fun cancel(){
        waiting?.close()
        waiting=null
        dialog?.dismiss()
        dialog=null
    }
    @Suppress("DEPRECATION")
    fun open(dart:Boolean,disconnected:(LocalMatch,String)->Unit){
        val cm=host.getSystemService(ConnectivityManager::class.java)
        val link=cm.allNetworks.firstNotNullOfOrNull { network ->
            if(cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)!=true)null
            else cm.getLinkProperties(network)?.linkAddresses?.firstOrNull {
                it.address is Inet4Address && it.address.isSiteLocalAddress && it.prefixLength in 8..30
            }
        }
        if(link==null){message("Connect both phones to the same private Wi-Fi first.");return}
        val local=link.address
        val prefix=local.hostAddress!!.substringBeforeLast('.')+"."
        val subnet=IpPrefixCompat(local,link.prefixLength)
        fun connect(peer:InetAddress?,code:Int){
            val hosting=peer==null
            lateinit var match:LocalMatch
            match=LocalMatch(hosting,local,peer,code,subnet::contains,{
                host.runOnUiThread {
                    if(waiting===match){
                        waiting=null
                        dialog?.dismiss()
                        dialog=null
                        joined(match)
                    }
                }
            },{ reason ->
                host.runOnUiThread {
                    if(waiting===match){cancel();message(reason)}
                    else disconnected(match,reason)
                }
            })
            waiting=match
            match.pad=Pad(dart=dart)
            dialog=AlertDialog.Builder(host).setTitle(if(hosting)"Waiting for player two" else "Joining room…")
                .setMessage(if(hosting)"Address    ${local.hostAddress}\nRoom code    $code\n\nShare these with your friend. Keep this screen open." else "Connecting over Wi-Fi")
                .setNegativeButton("Cancel"){_,_->cancel()}.setOnCancelListener{cancel()}.show()
            match.start()
        }
        fun join(){
            val layout=LinearLayout(host).apply{
                orientation=LinearLayout.VERTICAL
                val pad=(24*resources.displayMetrics.density).toInt()
                setPadding(pad,0,pad,0)
            }
            val address=EditText(host).apply {
                hint="Address shown on the other phone"
                if(link.prefixLength>=24)setText(prefix)
                setSelection(text.length)
                keyListener=android.text.method.DigitsKeyListener.getInstance("0123456789.")
                setSingleLine()
            }
            val code=EditText(host).apply{hint="Six-digit room code";inputType=InputType.TYPE_CLASS_NUMBER}
            layout.addView(address);layout.addView(code)
            val d=AlertDialog.Builder(host).setTitle("Join a Wi-Fi duel").setView(layout)
                .setPositiveButton("Join",null).setNegativeButton("Cancel",null).show()
            dialog=d
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val parts=address.text.toString().split('.').mapNotNull{it.toIntOrNull()?.takeIf{n->n in 0..255}}
                if(parts.size!=4 || address.text.count{it=='.'}!=3){address.error="Enter all four numbers";return@setOnClickListener}
                val peer=InetAddress.getByAddress(ByteArray(4){parts[it].toByte()})
                if(!subnet.contains(peer)){address.error="Use a different phone on this Wi-Fi";return@setOnClickListener}
                val pin=code.text.toString().toIntOrNull()
                if(pin==null || pin !in 100000..999999){code.error="Enter six digits";return@setOnClickListener}
                d.dismiss();connect(peer,pin)
            }
        }
        dialog=AlertDialog.Builder(host).setTitle("Wi-Fi duel")
            .setMessage("Use the same trusted Wi-Fi and app version. Both phones exchange local addresses and unencrypted game data. First to three cuts wins. One phone creates a room and the other joins it.")
            .setPositiveButton("Create room"){_,_->connect(null,100000+SecureRandom().nextInt(900000))}
            .setNeutralButton("Join room"){_,_->join()}.setNegativeButton("Cancel",null).show()
    }
}

private class IpPrefixCompat(private val local:InetAddress,bits:Int){
    private val mask=-1 shl (32-bits)
    private fun number(ip:InetAddress)=ip.address.fold(0){n,b->(n shl 8) or (b.toInt() and 255)}
    fun contains(peer:InetAddress):Boolean{
        if(peer !is Inet4Address || !peer.isSiteLocalAddress || peer==local)return false
        val address=number(peer)
        val suffix=address and mask.inv()
        return (address and mask)==(number(local) and mask) && suffix!=0 && suffix!=mask.inv()
    }
}
