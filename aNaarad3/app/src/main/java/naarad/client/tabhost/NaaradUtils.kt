/*
 * Copyright (C) 2026 Sanjay Bhatnagar
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should obtain a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package naarad.client.tabhost
import android.util.Log
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import java.io.BufferedReader
import java.io.IOException
import java.io.PrintWriter
import java.net.Socket
import org.json.JSONException
import android.view.Gravity
import android.security.NetworkSecurityPolicy
import android.os.Build
import kotlin.time.Duration.Companion.milliseconds

object NaaradUtils {

    const val DEFAULT_PORT            = 1234
    const val DEFAULT_SERVER          = "192.168.0.126"
    const val DEFAULT_PLOTTIMERANGE   = "2d"
    const val DEFAULT_RESYNCTIMESCALE = "30m"
    const val DEFAULT_PINGTIMEOUT     = "1m"
    const val DEFAULT_OFFLINETHRESHOLD = "3m"
    const val DEFAULT_WAKEUPGRACEPERIOD = "3s"
    
    var prefs: SharedPreferences? = null

    // ----------------------------------------------------------------------
    // Default time range of 30 min (in seconds)
    var livePlotReSyncTimescale: Double = currentPlotReSyncTimescale

    // The setter below is intended to be used only from the Settings tab UI
    var currentPlotReSyncTimescaleStr: String
        get() = getPreference("reSyncTimescale", DEFAULT_RESYNCTIMESCALE)
        set(value) {
            val newVal = parseHmsToSeconds(value)
            if (livePlotReSyncTimescale != newVal) {
                setPreference("reSyncTimescale", value)
                livePlotReSyncTimescale = newVal
            }
        }
    var currentPlotReSyncTimescale: Double             // User setting (infrequently changed)
        get() = parseHmsToSeconds(currentPlotReSyncTimescaleStr)
        set(value) {
            livePlotReSyncTimescale = value
        }

    // ----------------------------------------------------------------------
    // Default time range of 2 days (in seconds)
    var livePlotTimerange: Double = currentPlotTimerange

    // The setter below is intended to be used only from the Settings tab UI
    var currentPlotTimerangeStr: String
        get() = getPreference("plotTimerange", DEFAULT_PLOTTIMERANGE)
        set(value) {
            val newVal = parseHmsToSeconds(value)
            if (livePlotTimerange != newVal) {
                setPreference("plotTimerange", value)
                livePlotTimerange = newVal
                (MainActivity.activeInstance?.application as? NaaradApp)?.socketRepository?.abortSleeper()
            }
        }
    var currentPlotTimerange: Double             // User setting (infrequently changed)
        get() = parseHmsToSeconds(currentPlotTimerangeStr)
        set(value) {
            livePlotTimerange = value
        }

    // ----------------------------------------------------------------------
    // Timeout in seconds used to ping the server for live sensor data
    var livePingTimeout: Double = currentPingTimeout

    // The setter below is intended to be used only from the Settings tab UI
    var currentPingTimeoutStr: String
        get() = getPreference("pingTimeout", DEFAULT_PINGTIMEOUT)
        set(value) {
            val newVal = parseHmsToSeconds(value)
            if (livePingTimeout != newVal) {
                setPreference("pingTimeout", value)
                livePingTimeout = newVal
                (MainActivity.activeInstance?.application as? NaaradApp)?.socketRepository?.abortSleeper()
            }
        }
    var currentPingTimeout: Double                   // User setting (infrequently changed)
        get() = parseHmsToSeconds(currentPingTimeoutStr)
        set(value) {
            val oldVal = livePingTimeout
            livePingTimeout = value
            if (oldVal != value) {
                (MainActivity.activeInstance?.application as? NaaradApp)?.socketRepository?.abortSleeper()
            }
        }

    // ----------------------------------------------------------------------
    // Offline detection threshold in seconds
    var liveOfflineThreshold: Double = currentOfflineThreshold

    var currentOfflineThresholdStr: String
        get() = getPreference("offlineThreshold", DEFAULT_OFFLINETHRESHOLD)
        set(value) {
            val newVal = parseHmsToSeconds(value)
            if (liveOfflineThreshold != newVal) {
                setPreference("offlineThreshold", value)
                liveOfflineThreshold = newVal
            }
        }
    var currentOfflineThreshold: Double
        get() = parseHmsToSeconds(currentOfflineThresholdStr)
        set(value) {
            liveOfflineThreshold = value
        }

    // ----------------------------------------------------------------------
    // Wakeup grace period in seconds
    var liveWakeupGracePeriod: Double = currentWakeupGracePeriod

    var currentWakeupGracePeriodStr: String
        get() = getPreference("wakeupGracePeriod", DEFAULT_WAKEUPGRACEPERIOD)
        set(value) {
            val newVal = parseHmsToSeconds(value)
            if (liveWakeupGracePeriod != newVal) {
                setPreference("wakeupGracePeriod", value)
                liveWakeupGracePeriod = newVal
            }
        }
    var currentWakeupGracePeriod: Double
        get() = parseHmsToSeconds(currentWakeupGracePeriodStr)
        set(value) {
            liveWakeupGracePeriod = value
        }

    // ----------------------------------------------------------------------
    var serverName: String
        get() {
            return getPreference("serverName", DEFAULT_SERVER)
        }
        set(name) {
            setPreference("serverName", name)
        }

    var serverPort: Int
        get() {
            return getPreference("serverPort", DEFAULT_PORT)
        }
        set(port) {
            setPreference("serverPort", port)
        }
    //
    //---------------------------------------------------------------------------------------------
    //
    inline fun <reified T> setPreference(name: String?, value: T) {
        val prefsToUse = prefs ?: MainActivity.activeInstance?.getSharedPreferences("nSettings", Context.MODE_PRIVATE) ?: return
        val editor = prefsToUse.edit()

        when (value) {
            is String? -> editor.putString(name, value)
            is Int -> editor.putInt(name, value)
            is Boolean -> editor.putBoolean(name, value)
            is Long -> editor.putLong(name, value)
            is Float -> editor.putFloat(name, value)
            else -> throw IllegalArgumentException("Unsupported preference type: ${T::class.java.name}")
        }

        editor.apply()
    }

    inline fun <reified T> getPreference(name: String?, defValue: T): T {
        val prefsToUse = prefs ?: MainActivity.activeInstance?.getSharedPreferences("nSettings", Context.MODE_PRIVATE) ?: return defValue

        val result: Any? = when (T::class) {
            String::class -> prefsToUse.getString(name, defValue as? String)
            Int::class -> prefsToUse.getInt(name, defValue as Int)
            Boolean::class -> prefsToUse.getBoolean(name, defValue as Boolean)
            Long::class -> prefsToUse.getLong(name, defValue as Long)
            Float::class -> prefsToUse.getFloat(name, defValue as Float)
            else -> throw IllegalArgumentException("Unsupported preference type: ${T::class.java.name}")
        }

        return (result as? T) ?: defValue
    }

    fun initPreferences(context: Context) {
        val p = context.getSharedPreferences("nSettings", Context.MODE_PRIVATE)
        prefs = p

        currentPlotTimerangeStr = p.getString("plotTimerange", DEFAULT_PLOTTIMERANGE) ?: DEFAULT_PLOTTIMERANGE
        currentPlotReSyncTimescaleStr = p.getString("reSyncTimescale", DEFAULT_RESYNCTIMESCALE) ?: DEFAULT_RESYNCTIMESCALE
        currentPingTimeoutStr = p.getString("pingTimeout", DEFAULT_PINGTIMEOUT) ?: DEFAULT_PINGTIMEOUT
        currentOfflineThresholdStr = p.getString("offlineThreshold", DEFAULT_OFFLINETHRESHOLD) ?: DEFAULT_OFFLINETHRESHOLD
        currentWakeupGracePeriodStr = p.getString("wakeupGracePeriod", DEFAULT_WAKEUPGRACEPERIOD) ?: DEFAULT_WAKEUPGRACEPERIOD
        serverName = p.getString("serverName", DEFAULT_SERVER) ?: DEFAULT_SERVER
        serverPort = p.getInt("serverPort", DEFAULT_PORT)
    }
    //
    //---------------------------------------------------------------------------------------------
    // Do a light-weight check.  This is called for a large number of
    // messages and full JSON parsing may be too expensive.  For
    // Naarad, we assume that the place of origin of the message does
    // due diligence and emits a message containing a valid JSON
    // string bracketed by the delimiters.
    //
    // Optimized version: Uses char literals and scanning for '}'
    // starts beyond the location of '{'
    fun hasValidJSON(message: String): Boolean {
	val openIndex = message.indexOf('{')
	return openIndex >= 0 && message.indexOf('}', openIndex + 1) >= 0
    }

    // fun hasValidJSON(message: String): Boolean
    // {
    //     return ((message.contains('{')) && (message.contains('}')))
    // }
    //
    //---------------------------------------------------------------------------------------------
    //
    fun getJSONStr(message: String): String? {
	val jsonStart = message.indexOf('{')
	if (jsonStart < 0) return null
	val jsonEnd = message.lastIndexOf('}')
	return if (jsonEnd > jsonStart) message.substring(jsonStart, jsonEnd + 1) else null
    }

    // fun getJSONStr(message: String) : String?
    // {
    // 	var jsonStr : String? = null
    //     if (hasValidJSON(message)) {
    // 	    // Start and end determination is necessary since meta
    // 	    // information may be present before the JSON string in
    // 	    // the message.
    //         val jsonStart = message.indexOf('{')
    //         val jsonEnd = message.lastIndexOf('}')
    //         if (jsonStart >= 0 && jsonEnd > jsonStart)
    // 	    {
    // 		jsonStr = message.substring(jsonStart, jsonEnd + 1)
    // 	    }
    // 	}
    // 	return jsonStr
    // }
    //
    //---------------------------------------------------------------------------------------------
    //
    // Parses a time input string in DHMS format (e.g., "1d2h33m21s",
    // "1h30m20s", "2.1d", "1.5h", "10m", "45s", "120") and returns
    // the total time in seconds as a Double.
    //
    // - D (days) H (Hours), M (Minutes), and S (Seconds) are all
    // optional and case-insensitive.  - If no unit suffix (D, H, M, S)
    // is present (e.g. "120"), the input is treated as seconds.
    fun parseHmsToSeconds(input: String): Double {
	val text = input.trim()
	if (text.isEmpty()) return 0.0

	// Regex to capture optional days (d/D), hours (h/H), minutes (m/M), and seconds (s/S)
	val regex = Regex("(?i)(?:([0-9.]+)\\s*d)?\\s*(?:([0-9.]+)\\s*h)?\\s*(?:([0-9.]+)\\s*m)?\\s*(?:([0-9.]+)\\s*s)?")
	val match = regex.matchEntire(text)

	if (match != null) {
            val dStr = match.groupValues[1]
            val hStr = match.groupValues[2]
            val mStr = match.groupValues[3]
            val sStr = match.groupValues[4]

            // If at least one HMS unit was present in the input
            if (dStr.isNotEmpty() || hStr.isNotEmpty() || mStr.isNotEmpty() || sStr.isNotEmpty()) {
		val days = dStr.toDoubleOrNull() ?: 0.0
		val hours = hStr.toDoubleOrNull() ?: 0.0
		val minutes = mStr.toDoubleOrNull() ?: 0.0
		val seconds = sStr.toDoubleOrNull() ?: 0.0
		return (days * 3600*24) + (hours * 3600.0) + (minutes * 60.0) + seconds
            }
	}

	// Fallback: If no D, H, M, or S suffix was provided (e.g., "120"), treat as raw seconds
	return text.toDoubleOrNull() ?: 0.0
    }
    //
    //---------------------------------------------------------------------------------------------
    //
    fun parseMillisToTime(totalMillis: Long): String {
	val safeMillis = totalMillis.coerceAtLeast(0)

	return safeMillis.milliseconds.toComponents { days, hours, minutes, seconds, nanoseconds ->
            val hh = hours.toString().padStart(2, '0')
            val mm = minutes.toString().padStart(2, '0')
            val ss = seconds.toString().padStart(2, '0')
            // 1 centisecond (XX) = 10,000,000 nanoseconds
            val xx = (nanoseconds / 10_000_000).toString().padStart(2, '0')

            if (days > 0) {
		val dd = days.toString().padStart(2, '0')
		"${dd}d${hh}h${mm}m$ss.${xx}s"
            } else {
		"${hh}h${mm}m$ss.${xx}s"
            }
	}
    }
    //
    //---------------------------------------------------------------------------------------------
    //
    // Improved over existing version below
    //
    val nodeID2NdxMap: HashMap<Int?, Int?> = hashMapOf(
	// NodeID to Index
	1 to 0,
	3 to 1,
    )

    val defaultNodeOnlineMap: Map<Int, Boolean> =
	nodeID2NdxMap.keys.filterNotNull().associateWith { true }

    //
    // Keeping this version since this returns live values, which
    // _may_ be useful if we ever programmatically modify the HashMap
    // in realtime.
    //
    // val nodeID2NdxMap: HashMap<Int?, Int?>
    //     get() {
    //         val map = HashMap<Int?, Int?>()
    //         map[1] = 0
    //         map[3] = 1
    //         nodeID2Ndx = map
    //         return map
    //     }
    //
    // val defaultNodeOnlineMap: Map<Int, Boolean>
    //     get() = nodeID2NdxMap.keys.filterNotNull().associateWith { true }
    //
    //---------------------------------------------------------------------------------------------
    //
    @Suppress("UNCHECKED_CAST")
    fun getKeysAsArray(myMap: java.util.HashMap<*, *>): IntArray {
        val keys: MutableSet<Int> = myMap.keys as MutableSet<Int>
        val array = IntArray(keys.size)
        var index = 0
        for (element in keys) array[index++] = element
        return array
    }
    //
    //---------------------------------------------------------------------------------------------
    //
    fun mapNodeID2Ndx(nodeid: Int): Int {
        if (nodeid == 1) return 0
        if (nodeid == 3) return 1
        return kotlin.math.abs(nodeid) % 2
    }

    fun recreateView(v: View?): Boolean {
        if (v != null) {
            (v.parent as? ViewGroup)?.removeView(v)
            return true
        }
        return false
    }

    fun mkMessage(message: String): String {
        val n = message.length
        val totalLen = n.toString().length + n + 1
        return "$totalLen $message"
    }
    //
    //---------------------------------------------------------------------------------------------
    //
    fun toast(msg: String?, gravity: Int) {
        val ctx = MainActivity.activeInstance ?: return
        val mToast: Toast = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT)
        mToast.setGravity(gravity, 0, 0)
        mToast.show()
    }
    //
    //---------------------------------------------------------------------------------------------
    //
    fun uiToast(msg: String?, gravity: Int) {
        class ToastOnUIThread(var thisText: String?, var thisGravity: Int) : Runnable {
            override fun run() {
                toast(thisText, thisGravity)
            }
        }
        MainActivity.activeInstance?.runOnUiThread(ToastOnUIThread(msg, gravity))
    }
    // //
    // //---------------------------------------------------------------------------------------------
    // //
    // fun showToast(context: Context, msg: String?) {
    // 	if (msg.isNullOrBlank()) return
    // 	val appCtx = context.applicationContext
    // 	Handler(Looper.getMainLooper()).post {
    //         Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
    // 	}
    // }
    //
    //---------------------------------------------------------------------------------------------
    //
    val isWifiConnected: Boolean
        get() {
            val ctx = MainActivity.activeInstance ?: return false
            val connManager = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false

            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val activeNetwork = connManager.activeNetwork ?: return false
                val capabilities = connManager.getNetworkCapabilities(activeNetwork) ?: return false
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            } else {
                @Suppress("DEPRECATION")
                val mWifi = connManager.getNetworkInfo(ConnectivityManager.TYPE_WIFI)
                @Suppress("DEPRECATION")
                mWifi?.isConnected == true
            }
        }
    //
    //---------------------------------------------------------------------------------------------
    //
    @Throws(IOException::class)
    fun naaradReader_kt(socReader: BufferedReader): String? {
        val lenBuf = StringBuilder()
        var ch: Int
        while (socReader.read().also { ch = it } != -1) {
            val c = ch.toChar()
            if (c == ' ' && lenBuf.isNotEmpty()) break
            if (c.isDigit()) lenBuf.append(c)
        }
        if (lenBuf.isEmpty()) return null
        val msgLen = try {
            lenBuf.toString().toInt()
        } catch (e: NumberFormatException) {
            return null
        }

        val bodyBuf = StringBuilder()
        var count = 0
        while (count < msgLen && socReader.read().also { ch = it } != -1) {
            bodyBuf.append(ch.toChar())
            count++
        }

        return "${lenBuf} ${bodyBuf.toString().trim()}"
    }
    //
    //---------------------------------------------------------------------------------------------
    //
    @Throws(IOException::class)
    fun naaradReader(socReader: BufferedReader,
		     tag: String=""): String
    {
	var charsRead :Int = 0
	//char[] buffer = new char[1024];
	var oneChar: Char? = null
	var message=""
	// socReader.read() is a blocking call, which is
	// what we want since this is in a separate thread and
	// all that this thread does is wait for data to arrive,
	// and supply it to the plotter
	try
	{
	    // First read the message length.
	    //		while ((oneChar = (char)socReader.read()) != -1) && (charsRead < 1024))
	    oneChar=null
	    // while (charsRead < 1024)
	    while (charsRead < 16)
	    {
		oneChar = socReader.read().toChar()
		if ((oneChar == ' ') && (charsRead > 0))
		    break
		else
		{
		    message += oneChar
		    charsRead++
		}
	    }
	    // Convert the message length string to integer
	    //Log.d("NU::naaradReader","Msglen message:"+message)
	    var msgLen: Int
	    try
	    {
		msgLen = Integer.parseInt(message)
	    }
	    catch(nfe: NumberFormatException)
	    {
		Log.d("NU::naaradReader","Error in converting message length to integer");
		return "";
	    }
	    // Add blank to the message so far.  The read and
	    // add next msgLen characters to the message
	    // string.
	    //if (tag != "") Log.d("NU::naaradReader", tag+": Msglen:"+msgLen);

	    message+=" ";
	    // while (((int)(oneChar = (char)socReader.read()) != -1) &&
	    //        (charsRead < msgLen)
	    //        )
	    oneChar=null
	    charsRead=0
	    while (charsRead < msgLen)
	    {
		oneChar = socReader.read().toChar()

		// // Do a bit of lexical analaysis...
		if (oneChar != '}')
		{
		    message += oneChar;
		    charsRead++;
		}
		else break;
	    }
	    //if (tag != "") Log.d("NU::naaradReader" , tag+": message: "+message)

	    if (oneChar != '}')  throw JSONException("End \"}\" not found")
	    message += oneChar + "\n"
	    //		message += "\n"

	    return message;
	}
	catch (e: JSONException)
	{
	    Log.d("NU::naaradReader", e.message ?: "JSONException");
	    uiToast(e.message ?: "JSONException",Gravity.BOTTOM);
	    return "";
	}
    }
    //
    //---------------------------------------------------------------------------------------------
    //
    // @Throws(IOException::class, UnknownHostException::class)
    // fun naaradWriter(socWriter: PrintWriter, message: String) {
    //     socWriter.write(mkMessage(message))
    //     socWriter.flush()
    // }

    @Throws(IOException::class)
    fun naaradWriter(socWriter: PrintWriter?, message: String?) {
        if (socWriter == null) {
            throw IOException("Cannot write message: PrintWriter is null")
        }
        if (message.isNullOrEmpty()) {
            return
        }

        try {
            val formattedMsg = mkMessage(message)
            socWriter.write(formattedMsg)
            socWriter.flush()

            // PrintWriter suppresses IOExceptions internally; checkError() checks if write/flush failed
            if (socWriter.checkError()) {
                throw IOException("I/O error detected in PrintWriter while sending message: '$message'")
            }
        } catch (e: Exception) {
	    val errMsg="Failed to send message '$message': ${e.message}"
	    uiToast(errMsg,Gravity.BOTTOM)
            if (e is IOException) throw e
            throw IOException(errMsg, e)
        }
    }


    //
    //---------------------------------------------------------------------------------------------
    //
    // fun naaradSocket(hostName: String?, port: Int): Socket? {
    //     if (hostName.isNullOrEmpty() || port <= 0) return null
    //     return try {
    //         val clientSoc = Socket()
    //         clientSoc.soTimeout = 10000 //Time out receiving
    //         clientSoc.connect(java.net.InetSocketAddress(hostName, port), 20000) // TimeOut for connection
    //         if (clientSoc.isConnected) clientSoc else null
    //     } catch (e: Exception) {
    //         return null
    //     }
    // }

    @Throws(IOException::class)
    fun naaradSocket(hostName: String?, port: Int): Socket {
        if (hostName.isNullOrEmpty() || port <= 0) {
            throw IOException()
        }

        try {
            val clientSoc = Socket()
            clientSoc.soTimeout = 10000 // Timeout receiving
            clientSoc.connect(java.net.InetSocketAddress(hostName, port), 20000) // Timeout for connection

            if (clientSoc.isConnected) {
                return clientSoc
            } else {
                try { clientSoc.close() } catch (ignored: Exception) {}
                throw IOException("Failed to connect socket to $hostName:$port")
            }
        } catch (e: Exception) {
            // Rethrow exception or wrap with detailed host/port message
	    val errMsg="Error connection to $hostName:$port - ${e.message}"
	    uiToast(errMsg,Gravity.BOTTOM)
            throw IOException(errMsg, e)
        }
    }

    //
    //---------------------------------------------------------------------------------------------
    //
    fun isCleartextPermittedForHost(host: String): Boolean {
        return NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(host)
    }

}
