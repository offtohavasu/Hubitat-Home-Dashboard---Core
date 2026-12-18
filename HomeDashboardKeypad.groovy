/*
 * Home Dashboard Keypad (virtual driver)
 *
 * A virtual keypad that Lock Code Manager can manage. Select this device under
 * "locks and pads" for each user in Lock Code Manager; the codes are pushed here
 * with setCode and kept in the lockCodes attribute. Then select this device in
 * the Home Dashboard app under Security Keypad > "Keypads whose Lock Code Manager
 * codes verify keypad PINs".
 *
 * Install: Drivers Code > New Driver > paste > Save.
 * Create:  Devices > Add Device > Virtual > Type "Home Dashboard Keypad".
 */
import groovy.json.JsonOutput

metadata {
    definition(name: "Home Dashboard Keypad", namespace: "homedashboard", author: "YOUR NAME", importUrl: "https://raw.githubusercontent.com/offtohavasu/Hubitat-Home-Dashboard---Core/main/HomeDashboardKeypad.groovy") {
        capability "Actuator"
        capability "Sensor"
        capability "LockCodes"
        capability "SecurityKeypad"
    }
    preferences {
        input name: "pinLength", type: "number", title: "PIN length (digits)", defaultValue: 5, required: true
        input name: "logEnable", type: "bool", title: "Enable debug logging", defaultValue: false
    }
}

def installed() {
    state.codes = [:]
    sendEvent(name: "maxCodes", value: 30)
    sendEvent(name: "lockCodes", value: "{}")
    sendEvent(name: "securityKeypad", value: "disarmed")
    updated()
}

def updated() {
    Integer len = (settings.pinLength ?: 5) as Integer
    sendEvent(name: "codeLength", value: len)
    sendEvent(name: "maxCodes", value: 30)
}

private Map codeMap() {
    return (state.codes instanceof Map) ? state.codes : [:]
}

private void publishCodes() {
    sendEvent(name: "lockCodes", value: JsonOutput.toJson(codeMap()), isStateChange: true)
}

def setCode(codeposition, pincode, name = null) {
    String slot = codeposition?.toString()
    String pin = pincode?.toString()
    if (!slot || !pin) {
        log.warn "setCode needs a position and a code."
        return
    }
    Map codes = new LinkedHashMap(codeMap())
    boolean existed = codes.containsKey(slot)
    String codeName = name ? name.toString() : "Code ${slot}"
    codes[slot] = [name: codeName, code: pin]
    state.codes = codes
    publishCodes()
    sendEvent(name: "codeChanged", value: existed ? "changed" : "added", data: JsonOutput.toJson([codeName: codeName]), isStateChange: true,
        descriptionText: "${device.displayName} code ${slot} ${existed ? 'changed' : 'added'} (${codeName})")
    if (settings.logEnable) log.debug "setCode ${slot} (${codeName})"
}

def deleteCode(codeposition) {
    String slot = codeposition?.toString()
    Map codes = new LinkedHashMap(codeMap())
    if (codes.containsKey(slot)) {
        String codeName = codes[slot]?.name
        codes.remove(slot)
        state.codes = codes
        publishCodes()
        sendEvent(name: "codeChanged", value: "deleted", data: JsonOutput.toJson([codeName: codeName]), isStateChange: true,
            descriptionText: "${device.displayName} code ${slot} deleted")
    }
}

def getCodes() {
    publishCodes()
}

def setCodeLength(pincodelength) {
    sendEvent(name: "codeLength", value: pincodelength)
}

def armAway() { sendEvent(name: "securityKeypad", value: "armed away") }
def armHome() { sendEvent(name: "securityKeypad", value: "armed home") }
def armNight() { sendEvent(name: "securityKeypad", value: "armed night") }
def disarm() { sendEvent(name: "securityKeypad", value: "disarmed") }
def setEntryDelay(delay) { state.entryDelay = delay }
def setExitDelay(delay) { state.exitDelay = delay }
