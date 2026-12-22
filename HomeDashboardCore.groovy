
/*
 * Home Dashboard - Core
 * Version: 0.27.1
 *
 * MILESTONE 1F - LIVE HOME OVERVIEW
 * - OAuth-protected endpoints
 * - Responsive dashboard
 * - Hubitat room discovery
 * - Capability-based device authorization
 * - Clean device inventory
 * - Search and category/room filtering
 * - Expandable device technical details
 * - Dashboard-owned room organization
 * - Multiple device placements per dashboard room
 * - Custom room labels, visibility and ordering
 * - Live per-room device controls
 * - Validated Hubitat command execution
 * - Optional mirrored command settings across device placements
 *
 * Existing devices, drivers and apps are not modified.
 */

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import hubitat.helper.RMUtils

definition(
    name: "Home Dashboard - Core",
    namespace: "custom.dashboard",
    author: "YOUR NAME",
    description: "Locally hosted smart home dashboard with rooms, climate, security keypad, favorites and a photo screensaver",
    importUrl: "https://raw.githubusercontent.com/offtohavasu/Hubitat-Home-Dashboard---Core/main/HomeDashboardCore.groovy",
    iconUrl: "",
    iconX2Url: "",
    category: "Convenience",
    singleInstance: true,
    oauth: true
)

preferences {
    page(name: "mainPage")
}

mappings {
    path("/dashboard") {
        action: [GET: "dashboard"]
    }
    path("/api/status") {
        action: [GET: "apiStatus"]
    }
    path("/api/devices") {
        action: [GET: "apiDevices"]
    }
    path("/api/device-states") {
        action: [GET: "apiDeviceStates"]
    }
    path("/api/config") {
        action: [GET: "apiConfig"]
    }
    path("/api/config/save") {
        action: [POST: "apiConfigSave"]
    }
    path("/api/edit-auth") {
        action: [GET: "apiEditAuth"]
    }
    path("/api/command") {
        action: [POST: "apiCommand"]
    }
    path("/api/keypad") {
        action: [POST: "apiKeypad"]
    }
    path("/api/shortcut") {
        action: [POST: "apiShortcut"]
    }
    path("/api/photos") {
        action: [GET: "apiPhotos"]
    }
    path("/api/rules") {
        action: [GET: "apiRules"]
    }
    path("/api/lighting-bulk") {
        action: [POST: "apiLightingBulk"]
    }
    path("/api/calendar-devices") {
        action: [GET: "apiCalendarDevices"]
    }
    path("/api/calendar-frame") {
        action: [GET: "apiCalendarFrame"]
    }
}

/* =================================================
   CONFIGURATION
================================================= */

def mainPage() {
    if (!state.accessToken) {
        try {
            createAccessToken()
        } catch (e) {
            log.error "OAuth initialization failed: ${e.message}"
        }
    }

    dynamicPage(
        name: "mainPage",
        title: "Home Dashboard - Core",
        install: true,
        uninstall: true
    ) {
        section("Dashboard") {
            paragraph "Home Dashboard core application."

            input "homeName", "text",
                title: "Name of Home",
                description: "Displayed in the dashboard header on the Home page.",
                defaultValue: "Home",
                required: false

            if (state.accessToken) {
                paragraph """
                    <a href="${dashboardUrl()}" target="_blank"
                       style="display:inline-block;background:#315EAA;
                       color:white;padding:12px 20px;border-radius:8px;
                       text-decoration:none;font-weight:bold;">
                       OPEN DASHBOARD
                    </a>
                """
            }
        }

        section("Dashboard Editing Security") {
            input "homeEditEnabledApp", "bool", title: "Enable Dashboard Editing", defaultValue: false, required: false
            input "homeEditPinInputApp", "password", title: "Set or Change Editing PIN (4–8 digits)", description: "Leave blank to keep the current PIN. The PIN is hashed when you save the app.", required: false
            paragraph "The PIN is managed here in Hubitat. Dashboard users can enter it to edit the layout of the Home page and room dashboards, but cannot change it."
        }

        section("Device Discovery") {
            paragraph """
                Select the devices this dashboard is authorized to
                inspect. Devices selected in multiple categories
                are automatically deduplicated.
            """

            input "actuatorDevices", "capability.actuator",
                title: "Actuator Devices", multiple: true,
                required: false, showFilter: true

            input "sensorDevices", "capability.sensor",
                title: "Sensor Devices", multiple: true,
                required: false, showFilter: true

            input "switchDevices", "capability.switch",
                title: "Switch Devices", multiple: true,
                required: false, showFilter: true

            input "musicDevices", "capability.musicPlayer",
                title: "Music Player Devices", multiple: true,
                required: false, showFilter: true

            input "thermostatDevices", "capability.thermostat",
                title: "Thermostats", multiple: true,
                required: false, showFilter: true

            input "lockDevices", "capability.lock",
                title: "Lock Devices", multiple: true,
                required: false, showFilter: true

            input "motionDevices", "capability.motionSensor",
                title: "Motion Sensors", multiple: true,
                required: false, showFilter: true

            input "contactDevices", "capability.contactSensor",
                title: "Contact Sensors", multiple: true,
                required: false, showFilter: true

            input "temperatureDevices",
                "capability.temperatureMeasurement",
                title: "Temperature Sensors", multiple: true,
                required: false, showFilter: true

            input "presenceDevices", "capability.presenceSensor",
                title: "Presence Sensors", multiple: true,
                required: false, showFilter: true

            input "powerDevices", "capability.powerMeter",
                title: "Power Meters", multiple: true,
                required: false, showFilter: true

            input "cameraDevices", "capability.videoCamera",
                title: "Camera Devices", multiple: true,
                required: false, showFilter: true

            paragraph "Authorized devices: ${getAuthorizedDevices().size()}"
        }

        section("Security Keypad") {
            paragraph "The Security page can show a keypad with Arm Home, Arm Away, Disarm and Panic buttons. Each button runs the Rule Machine rules you choose here. Disarm (and optionally arming) is only allowed after the typed code is verified against the codes on the locks selected below, which Lock Code Manager maintains."
            Map keypadRuleOptions = keypadRuleOptionsMap()
            paragraph "Rule Machine rules found: ${keypadRuleOptions.size()}"
            input "keypadRulesArmHome", "enum", title: "Rules to run for Arm Home", options: keypadRuleOptions, multiple: true, required: false
            input "keypadRulesArmAway", "enum", title: "Rules to run for Arm Away", options: keypadRuleOptions, multiple: true, required: false
            input "keypadRulesDisarm", "enum", title: "Rules to run for Disarm (after a valid code)", options: keypadRuleOptions, multiple: true, required: false
            input "keypadRulesPanic", "enum", title: "Rules to run for Panic", options: keypadRuleOptions, multiple: true, required: false
            if (!keypadRuleOptions) {
                paragraph "Rule Machine rules could not be listed. As a fallback you can type rule IDs below, separated by commas. A rule's ID is the number at the end of its page address in Hubitat (/installedapp/configure/123)."
                input "keypadRuleIdsArmHome", "text", title: "Rule IDs for Arm Home", required: false
                input "keypadRuleIdsArmAway", "text", title: "Rule IDs for Arm Away", required: false
                input "keypadRuleIdsDisarm", "text", title: "Rule IDs for Disarm", required: false
                input "keypadRuleIdsPanic", "text", title: "Rule IDs for Panic", required: false
            }
            input "keypadCodeLocks", "capability.lock", title: "Locks whose Lock Code Manager codes verify keypad PINs", multiple: true, required: false, showFilter: true
            input "keypadCodePads", "capability.securityKeypad", title: "Keypads whose Lock Code Manager codes verify keypad PINs (for example the Home Dashboard Keypad device)", multiple: true, required: false, showFilter: true
            paragraph "Selected for code verification right now: ${((settings.keypadCodeLocks ?: []) as List).size()} lock(s), ${((settings.keypadCodePads ?: []) as List).size()} keypad(s)."
            input "keypadRequireCodeToArm", "bool", title: "Also require a valid code for Arm Home and Arm Away", defaultValue: false, required: false
            paragraph "Panic never asks for a code. After 5 invalid codes the keypad locks for 5 minutes."
        }

        section("Screensaver") {
            paragraph "Show a clock, or a photo slideshow with a clock and temperature, after the dashboard has been idle. Tapping the screen and security alerts can each wake it, and you choose them separately below."
            input "screensaverEnabled", "bool", title: "Enable screensaver", defaultValue: false, required: false
            input "screensaverMode", "enum", title: "Screensaver style", options: ["Clock", "Photos"], defaultValue: "Clock", required: false
            input "screensaverIdleMinutes", "number", title: "Start after this many idle minutes", defaultValue: 5, range: "1..120", required: false
            input "screensaverSlideSeconds", "number", title: "Seconds per photo", defaultValue: 15, range: "5..300", required: false
            input "screensaverSources", "textarea", title: "Photo sources, one per line: a public Google Photos shared-album link, or direct image URLs", required: false
            input "screensaverNightEnabled", "bool", title: "Dim to a quiet clock at night", defaultValue: true, required: false
            input "screensaverNightStart", "number", title: "Night starts at hour (0-23)", defaultValue: 22, range: "0..23", required: false
            input "screensaverNightEnd", "number", title: "Night ends at hour (0-23)", defaultValue: 6, range: "0..23", required: false
            input "screensaverFit", "enum", title: "Photo scaling", options: ["Fill the screen (crops edges)", "Fit whole photo (black bars)"], defaultValue: "Fill the screen (crops edges)", required: false
            input "screensaverTapWake", "bool", title: "Wake when the screen is tapped", defaultValue: true, required: false
            input "screensaverWake", "bool", title: "Wake and open Security when a door unlocks or a window or door opens", defaultValue: true, required: false
        }

        section("Access link") {
            paragraph "Anyone who has the dashboard link can view and control the devices you selected above. Keep it on your home network. Do not post it, and do not expose it to the internet. If the link is ever shared by mistake, regenerate it here, then open the dashboard again from OPEN DASHBOARD and re-bookmark it on your tablets."
            input "regenerateAccessLink", "button", title: "Regenerate access link"
        }

        section("Installation") {
            paragraph "Version: ${appVersion()}"
            paragraph "Hosting: Hubitat local hub"
            paragraph "Authentication: OAuth access token"
            paragraph "Device discovery: Capability-based"
            paragraph "Existing Hubitat devices and apps are not modified."
        }
    }
}

String appVersion() { return "0.27.1" }

def dashboardUrl() {
    return "${getFullLocalApiServerUrl()}/dashboard?access_token=${state.accessToken}"
}

/* =================================================
   DEVICE COLLECTION
================================================= */

def getAuthorizedDevices() {
    List selectedDevices = []

    List selections = [
        actuatorDevices,
        sensorDevices,
        switchDevices,
        musicDevices,
        thermostatDevices,
        lockDevices,
        motionDevices,
        contactDevices,
        temperatureDevices,
        presenceDevices,
        powerDevices,
        cameraDevices
    ]

    selections.each { selection ->
        if (selection) {
            if (selection instanceof Collection) {
                selectedDevices.addAll(selection)
            } else {
                selectedDevices << selection
            }
        }
    }

    Map uniqueDevices = [:]

    selectedDevices.each { dev ->
        if (dev != null) {
            uniqueDevices[dev.id.toString()] = dev
        }
    }

    return uniqueDevices.values().toList()
}

/* =================================================
   LIFECYCLE
================================================= */

def installed() {
    log.info "Home Dashboard Core installed."
    initializeDashboard()
}

def updated() {
    log.info "Home Dashboard Core updated."
    applyHomeEditSecuritySettings()
    initializeDashboard()
}

def applyHomeEditSecuritySettings() {
    Map cfg = ensureDashboardConfig()
    cfg.homeEditEnabled = (settings.homeEditEnabledApp == true)
    String newPin = settings.homeEditPinInputApp?.toString()?.trim() ?: ""
    if (newPin) {
        if (!(newPin ==~ /\d{4,8}/)) {
            log.warn "Home Dashboard editing PIN was not changed: PIN must contain 4 to 8 digits."
        } else {
            state.homeEditPinSalt = UUID.randomUUID().toString()
            state.homeEditPinHash = hashHomeEditPin(state.homeEditPinSalt.toString(), newPin)
            state.homeEditPinFailures = 0
            state.homeEditPinLockedUntil = 0L
            log.info "Home Dashboard editing PIN updated from Hubitat app settings."
        }
        try { app.removeSetting("homeEditPinInputApp") } catch (ignored) {
            try { app.updateSetting("homeEditPinInputApp", [value:"", type:"password"]) } catch (ignoredAgain) {}
        }
    }
    state.dashboardConfig = cfg
}

def appButtonHandler(String buttonName) {
    if (buttonName == "regenerateAccessLink") {
        try { revokeAccessToken() } catch (e) { log.warn "Could not revoke the old access token: ${e.message}" }
        state.accessToken = null
        try {
            createAccessToken()
            log.warn "Home Dashboard access link was regenerated. Old links no longer work."
        } catch (e) {
            log.error "Could not create a new access token: ${e.message}"
        }
    }
}

def uninstalled() {
    log.info "Home Dashboard Core removed."
    unsubscribe()
}

def initializeDashboard() {
    if (!state.accessToken) {
        createAccessToken()
    }

    if (!state.dashboardConfig) {
        state.dashboardConfig = [
            version: appVersion(),
            theme: "dark",
            pages: [],
            favorites: [],
            rooms: [],
            placements: [:],
            lastUpdated: now()
        ]
    }

    ensureDashboardConfig()
    log.info "Dashboard initialized."
}

/* =================================================
   DASHBOARD INTERFACE
================================================= */

def dashboard() {
    String apiBase = getFullLocalApiServerUrl()

    String statusUrl =
        "${apiBase}/api/status?access_token=${state.accessToken}"

    String devicesUrl =
        "${apiBase}/api/devices?access_token=${state.accessToken}"
    String calendarDevicesUrl =
        "${apiBase}/api/calendar-devices?access_token=${state.accessToken}"
    String calendarFrameUrl =
        "${apiBase}/api/calendar-frame?access_token=${state.accessToken}"

    String html = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Home Dashboard</title>
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">

<style>
* { box-sizing:border-box; }
.home-component > .agenda-card { display:flex !important; flex-direction:column; }
.home-component > .agenda-card .agenda-frame { flex:1 1 0; min-height:140px; margin-top:10px; border-radius:8px; overflow:hidden; position:relative; }
.agenda-frame.has-frame { background:#fff; }
.home-component > .agenda-card .agenda-frame iframe { position:absolute; top:0; left:0; width:100%; height:100%; min-height:0; border:0; }
.calendar-frame { width:100%; overflow-x:auto; margin-top:14px; background:#fff; border-radius:8px; }
#calendarPageEvents.calendar-frame iframe { min-height:calc(100vh - 240px); }
.calendar-frame iframe { display:block; width:100% !important; max-width:100%; min-height:600px; border:0 !important; }

body {
    margin:0;
    background:#171C28;
    color:#F4F6FC;
    font-family:Arial,Helvetica,sans-serif;
}

.app { display:flex; min-height:100vh; }

.sidebar {
    position:fixed;
    z-index:1200;
    top:0;
    bottom:0;
    left:0;
    width:min(290px,84vw);
    overflow-y:auto;
    background:#111722;
    padding:22px 16px;
    border-right:1px solid #293244;
    box-shadow:18px 0 48px rgba(0,0,0,.38);
    transform:translateX(-105%);
    transition:transform .24s ease;
}
.sidebar.open { transform:translateX(0); }
.drawer-heading { display:flex; align-items:flex-start; justify-content:space-between; gap:12px; }
.brand {
    font-size:19px;
    font-weight:700;
    margin:4px 0 28px;
    line-height:1.3;
}
.drawer-close {
    border:0;
    background:transparent;
    color:#D8E2F2;
    font-size:29px;
    line-height:1;
    padding:2px 7px;
    cursor:pointer;
}
.drawer-backdrop {
    position:fixed;
    inset:0;
    z-index:1190;
    background:rgba(0,0,0,.58);
    opacity:0;
    visibility:hidden;
    transition:opacity .24s ease,visibility .24s ease;
}
.drawer-backdrop.open { opacity:1; visibility:visible; }
.header-left { display:flex; align-items:center; gap:14px; min-width:0; }
.hamburger-button {
    width:42px;
    height:42px;
    flex:0 0 42px;
    display:flex;
    flex-direction:column;
    justify-content:center;
    align-items:center;
    gap:5px;
    border:1px solid #39465C;
    border-radius:9px;
    background:#202A3B;
    cursor:pointer;
}
.hamburger-button:hover { background:#29384F; }
.hamburger-button span { display:block; width:19px; height:2px; border-radius:2px; background:#F4F6FC; }

.nav-section-label { color:#7F8DA5; font-size:10px; font-weight:700; letter-spacing:1.1px; text-transform:uppercase; padding:16px 12px 7px; }
.nav-item {
    display:block;
    padding:12px;
    margin-bottom:7px;
    border-radius:9px;
    color:#AAB4C8;
    font-size:14px;
    cursor:pointer;
}

.nav-item:hover { background:#202B3D; }

.nav-item.active {
    background:#28364D;
    color:white;
}

.content {
    flex:1;
    min-width:0;
    padding:32px;
}

.header {
    display:flex;
    justify-content:space-between;
    align-items:center;
    gap:15px;
    margin-bottom:28px;
}

h1 { font-size:28px; margin:0 0 7px; user-select:none; -webkit-user-select:none; }

.subtitle { color:#9AA8BC; font-size:14px; }

.status { color:#77D7A2; font-size:12px; }
.header-datetime { color:#D8E2F2; font-size:13px; text-align:right; white-space:nowrap; line-height:1.5; }
@media(max-width:600px) {
    .header-datetime { font-size:11px; }
}

.grid {
    display:grid;
    grid-template-columns:repeat(auto-fit,minmax(200px,1fr));
    gap:15px;
}

.weather-card { min-width:0; }
.home-layout-grid { --home-row-h:110px; display:grid; grid-template-columns:repeat(6,minmax(0,1fr)); grid-auto-flow:row dense; grid-auto-rows:var(--home-row-h); gap:15px; align-items:stretch; min-width:0; }
.home-visual-edit-toolbar { display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap;margin:0 0 14px;padding:10px 13px;border:1px solid #59749A;border-radius:10px;background:#202E43;color:#DCE8FA;font-size:12px; }
.home-visual-edit-toolbar > div { display:flex;gap:8px; }
.home-component > .room-device-card { height:100%; min-height:0; box-sizing:border-box; overflow:hidden; }
.home-editing .live-controls { pointer-events:none; }
.hsm-armed { color:#77D7A2; }
.hsm-disarmed { color:#E2B96F; }
.hsm-pending { color:#8FB8FF; }
.home-layout-group-grid { --home-col:1; --home-row:1; --home-col-start:auto; --home-row-start:auto; }
.home-editing .home-component,.home-editing .home-layout-group { position:relative;outline:2px dashed #80AFFF;outline-offset:2px;cursor:grab; }
.home-editing .home-component:active,.home-editing .home-layout-group:active { cursor:grabbing; }
.home-edit-resize { padding:0;position:absolute;right:5px;bottom:5px;z-index:7;width:30px;height:30px;border-radius:7px;border:1px solid #8DB8FF;background:#263D5B;color:#fff;cursor:nwse-resize;touch-action:none;user-select:none;box-shadow:0 2px 8px rgba(0,0,0,.35); }
.home-edit-move { display:flex;align-items:center;justify-content:center;padding:0;position:absolute;left:5px;top:5px;z-index:7;width:30px;height:30px;border-radius:7px;border:1px solid #8DB8FF;background:#263D5B;color:#fff;cursor:grab;touch-action:none;user-select:none;box-shadow:0 2px 8px rgba(0,0,0,.35); }
.home-edit-dragging { opacity:.45;outline:3px solid #80AFFF!important; }
.home-edit-drop-target { outline:3px solid #77D7A2!important; }
.home-editing .home-component > .card,.home-editing .home-layout-group { user-select:none; }
.home-component { min-width:0; grid-column:var(--home-col-start,auto) / span var(--home-col,1); grid-row:var(--home-row-start,auto) / span var(--home-row,1); }
.home-component > .card { height:100%; min-height:100%; box-sizing:border-box; overflow:hidden; }
.home-layout-group { overflow:hidden; }
.fit-wrap { display:block; }
.home-layout-group { grid-column:var(--home-col-start,auto) / span var(--home-col,1); grid-row:var(--home-row-start,auto) / span var(--home-row,1); background:#202A3B; border:1px solid #465670; border-radius:13px; padding:15px; min-width:0; }
.home-layout-group-grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(190px,1fr)); gap:12px; }
.home-layout-editor-row { background:#202A3B;border:1px solid #39465C;border-radius:10px;padding:12px;margin:8px 0;cursor:grab; }
.home-layout-editor-row.dragging { opacity:.45;border-style:dashed; }
.home-layout-editor-row.drag-over { border-color:#80AFFF;box-shadow:0 0 0 2px rgba(128,175,255,.2); }
.home-layout-preview { display:flex;align-items:center;justify-content:space-between;gap:12px; }
.home-layout-size-select { min-width:78px;padding:7px;border-radius:8px;background:#151C29;color:#EAF1FA;border:1px solid #465670; }
.home-layout-muted { color:#9AA8BC;font-size:11px;margin-top:3px; }
@media(max-width:900px){.home-layout-grid{grid-template-columns:repeat(3,minmax(0,1fr));}.home-component,.home-layout-group{grid-column:var(--home-col-start,auto) / span min(var(--home-col,1),3);}}
@media(max-width:600px){.home-layout-grid{grid-template-columns:minmax(0,1fr);}.home-component,.home-layout-group{grid-column:1 / span 1 !important;grid-row:auto / span var(--home-row,1);}}
.home-layout-group { background:#202A3B; border:1px solid #465670; border-radius:13px; padding:15px; min-width:0; }
.home-layout-group-title { font-size:14px; font-weight:700; margin:0 0 12px; }
.home-layout-group-grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(190px,1fr)); gap:12px; }
.home-layout-row { display:flex;align-items:center;gap:10px;padding:11px 0;border-bottom:1px solid #39465C; }
.home-layout-row:last-child { border-bottom:0; }
.home-layout-row-main { flex:1;min-width:0; }
.home-layout-line-select { min-width:100px;max-width:120px;padding:7px 8px;border-radius:8px;background:#151C29;color:#EAF1FA;border:1px solid #465670; }
.home-layout-editor-hint { color:#9AA8BC;font-size:12px;margin:4px 0 12px; }
.home-layout-row-actions { display:flex;gap:5px;align-items:center; }
.home-layout-row .small-button { padding:6px 10px; }
.home-layout-muted { color:#9AA8BC;font-size:11px;margin-top:3px; }
.weather-current { display:flex; align-items:center; gap:13px; margin:2px 0 8px; }
.weather-radar-map { width:100%; flex:1 1 auto; height:auto; min-height:120px; border-radius:9px; overflow:hidden; background:#151C29; }
.weather-radar-card { min-width:0; display:flex; flex-direction:column; }
.radar-toolbar { display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:10px; }
.radar-toolbar .weather-updated { margin:0 0 0 auto; }
.weather-radar-card a { color:#8FB8FF; }
.leaflet-container { font:12px Arial,Helvetica,sans-serif; }
.weather-icon { font-size:38px; line-height:1; min-width:44px; text-align:center; }
.weather-range { color:#D8E2F2; font-size:12px; margin-top:8px; }
.weather-forecast { display:grid; grid-template-columns:repeat(4,minmax(0,1fr)); gap:5px; margin-top:12px; padding-top:10px; border-top:1px solid #39465C; }
.weather-day { min-width:0; text-align:center; color:#AAB4C8; font-size:10px; }
.weather-day-icon { font-size:17px; margin:3px 0; }
.weather-day-temp { color:#F4F6FC; font-size:10px; white-space:nowrap; }
.weather-updated { color:#8492A8; font-size:10px; margin-top:9px; }

.card {
    background:#252E40;
    border:1px solid #303C51;
    border-radius:13px;
    padding:20px;
}

.card-title { font-size:15px; font-weight:600; margin-bottom:12px; }

.card-value { font-size:27px; font-weight:700; }

.card-detail { color:#AAB4C8; font-size:12px; margin-top:8px; }

.section-title { font-size:18px; margin:28px 0 14px; }

.room {
    background:#252E40;
    border:1px solid #303C51;
    border-radius:10px;
    padding:15px;
    margin-bottom:9px;
}

.toolbar {
    display:flex;
    flex-wrap:wrap;
    gap:10px;
    margin-bottom:17px;
}

.search {
    flex:1;
    min-width:180px;
}

.search,.filter {
    padding:12px;
    border:1px solid #39465C;
    background:#252E40;
    color:white;
    border-radius:8px;
    font-size:13px;
}

.filter { min-width:145px; }

.device {
    position:relative;
    background:linear-gradient(145deg,#171B24 0%,#11151D 100%);
    border:1px solid rgba(139,164,202,.13);
    border-radius:19px;
    margin:0;
    padding:16px;
    min-width:0;
    overflow:hidden;
    box-shadow:0 7px 22px rgba(0,0,0,.20),inset 0 1px 0 rgba(255,255,255,.035);
    transition:transform .18s ease,border-color .18s ease,box-shadow .18s ease;
}
.device:hover { transform:translateY(-2px); border-color:rgba(145,181,232,.30); box-shadow:0 12px 26px rgba(0,0,0,.27); }
.device-main { padding:12px 14px; }
.device-top { display:flex; align-items:center; justify-content:space-between; gap:12px; }
.device-heading { display:flex; align-items:center; gap:11px; min-width:0; }
.device-icon { width:39px; height:39px; flex:0 0 39px; display:grid; place-items:center; border-radius:13px; color:#E5EEFF; background:rgba(120,151,197,.12); border:1px solid rgba(143,178,225,.13); font-size:20px; }
.device-name { font-size:15px; font-weight:650; letter-spacing:.05px; color:#F6F8FC; line-height:1.25; overflow-wrap:anywhere; }
.device-category { font-size:10px; font-weight:650; letter-spacing:.3px; color:#AFC9F2; background:rgba(94,139,205,.10); border:1px solid rgba(129,168,224,.13); border-radius:20px; padding:4px 9px; white-space:nowrap; }
.device-meta { color:#8996AA; font-size:11px; margin-top:5px; }
.state-list { display:flex; flex-wrap:wrap; gap:7px; margin-top:15px; }
.state-chip { display:inline-flex; align-items:center; gap:5px; background:#202633; border:1px solid rgba(128,151,183,.10); color:#C9D5E7; border-radius:9px; padding:6px 9px; font-size:10.5px; }
.state-chip.state-on { color:#A9E6C1; background:rgba(38,132,83,.13); border-color:rgba(95,190,137,.20); }
.state-chip.state-off { color:#AAB5C5; }
.device-primary-state { margin-left:auto; font-size:11px; font-weight:650; border-radius:20px; padding:5px 10px; white-space:nowrap; }
.device-primary-state.is-on { color:#9BE2B8; background:rgba(45,153,94,.15); border:1px solid rgba(95,190,137,.24); }
.device-primary-state.is-off { color:#B8C4D5; background:rgba(130,147,171,.12); border:1px solid rgba(130,147,171,.16); }
.live-controls { border-top:1px solid rgba(128,151,183,.10); margin-top:14px; padding-top:10px; }
.live-controls .detail-heading { margin:4px 0 7px; }
.live-control-row { display:flex; align-items:center; flex-wrap:wrap; gap:8px; padding:4px 0; }
.live-control-row .small-button { padding:8px 13px; }
.empty-rooms { margin-top:18px; border:1px dashed #33425F; border-radius:14px; padding:4px 12px 12px; }
.empty-rooms > summary { cursor:pointer; padding:12px 2px; font-weight:700; color:#D8E2F2; }
.empty-rooms .room-admin { margin-top:10px; }
.device-type-picker { display:inline-flex; align-items:center; gap:6px; color:#AAB4C8; font-size:13px; }
.thermostat-control { display:flex; flex-direction:column; gap:10px; margin-top:6px; }
.security-grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(300px,1fr)); gap:16px; align-items:start; }
.security-lock-row { display:flex; align-items:center; gap:12px; flex-wrap:wrap; padding:10px 0; border-top:1px solid rgba(128,151,183,.12); }
.security-lock-row > div:first-child { flex:1; min-width:140px; }
.security-lock-buttons { display:flex; gap:8px; }
.security-lock-state.is-locked { color:#4fd08a; } .security-lock-state.is-open { color:#ff9a4d; }
.keypad-display { font-size:28px; letter-spacing:6px; text-align:center; padding:12px; margin:10px 0; border-radius:12px; background:rgba(128,151,183,.10); }
.keypad-pad { display:grid; grid-template-columns:repeat(3,1fr); gap:8px; max-width:260px; margin:0 auto 12px; }
.keypad-key { padding:14px 0; font-size:18px; }
.keypad-message { min-height:22px; margin:8px 0; padding:8px 12px; border-radius:10px; font-size:15px; font-weight:600; text-align:center; background:rgba(128,151,183,.10); }
.keypad-message.is-error { background:rgba(208,80,80,.18); color:#ff8b8b; }
.keypad-message.is-ok { background:rgba(79,208,138,.16); color:#4fd08a; }
.small-button.keypad-panic { background:#c0262d !important; border-color:#e05a5a !important; color:#fff !important; text-transform:uppercase; font-weight:700; letter-spacing:1px; }
.security-card { height:100%; box-sizing:border-box; }
.screensaver { position:fixed; inset:0; z-index:9999; background:#000; overflow:hidden; cursor:none; }
.screensaver.hidden { display:none; }
.ss-img { position:absolute; inset:0; width:100%; height:100%; object-fit:cover; opacity:0; transition:opacity 1.6s ease; }
.ss-img.is-visible { opacity:1; }
.screensaver.ss-fit .ss-img { object-fit:contain; }
.ss-shade { position:absolute; inset:0; background:linear-gradient(0deg, rgba(0,0,0,.62), rgba(0,0,0,0) 45%); }
.ss-overlay { position:absolute; left:4vw; bottom:5vh; color:#fff; text-shadow:0 2px 14px rgba(0,0,0,.7); transition:transform 2s ease; }
.ss-overlay.ss-centered { left:50%; bottom:auto; top:50%; margin:0; text-align:center; translate:-50% -50%; }
.ss-time { font-size:clamp(56px,13vw,200px); font-weight:300; line-height:1; letter-spacing:-2px; }
.ss-date { font-size:clamp(18px,2.6vw,38px); font-weight:400; opacity:.9; margin-top:6px; }
.ss-temp { font-size:clamp(22px,3.4vw,48px); font-weight:300; margin-top:8px; opacity:.95; }
.screensaver.ss-night .ss-overlay { opacity:.42; }
.screensaver.ss-night .ss-shade { display:none; }
.card.statusline-card { height:100%; box-sizing:border-box; display:flex; align-items:center; padding:10px 14px; }
.status-pills { display:flex; flex-wrap:wrap; gap:8px; align-items:center; }
.status-pill { padding:8px 14px; border-radius:999px; font-size:14px; font-weight:600; background:rgba(128,151,183,.14); color:#D8E2F2; }
.status-pill.is-ok { background:rgba(79,208,138,.16); color:#4fd08a; }
.status-pill.is-warn { background:rgba(255,154,77,.18); color:#ffab6b; }
.room-device-card.is-on { box-shadow:0 0 0 1px rgba(255,198,92,.40), 0 0 26px rgba(255,190,80,.14); background-image:linear-gradient(180deg, rgba(255,198,92,.07), rgba(255,198,92,0) 55%); }
.room-device-card.is-on .device-icon { color:#ffc65c; background:rgba(255,198,92,.16); border-color:rgba(255,198,92,.30); }
.room-device-card.is-alert { box-shadow:0 0 0 1px rgba(255,120,90,.45), 0 0 22px rgba(255,110,80,.12); }
.room-device-card.is-alert .device-icon { color:#ff8a6b; background:rgba(255,120,90,.15); }
.card.fav-card { height:100%; box-sizing:border-box; padding:0; display:flex; overflow:hidden; }
.fav-button { width:100%; height:100%; display:flex; flex-direction:column; align-items:center; justify-content:center; gap:4px; background:transparent; border:0; color:inherit; cursor:pointer; font:inherit; padding:8px; }
.fav-button.is-active { background:rgba(79,208,138,.14); }
.fav-name { font-size:20px; font-weight:700; text-align:center; }
.fav-detail { font-size:13px; color:#AAB4C8; }
.fav-edit-row { display:flex; gap:8px; flex-wrap:wrap; align-items:center; padding:6px 0; }
.keypad-commands { display:flex; flex-wrap:wrap; justify-content:center; gap:8px; margin-top:8px; }
.security-edit-toggle { display:flex; align-items:center; gap:10px; flex-wrap:wrap; padding:6px 0; }
.thermo-head { display:flex; align-items:baseline; gap:10px; flex-wrap:wrap; }
.thermo-current { font-size:34px; font-weight:800; line-height:1.1; }
.thermo-state { color:#AAB4C8; font-size:13px; }
.thermo-row { display:flex; align-items:center; gap:8px; flex-wrap:wrap; }
.thermo-label { min-width:44px; color:#AAB4C8; font-size:13px; font-weight:700; }
.thermo-setpoint { min-width:64px; text-align:center; font-size:22px; font-weight:700; }
.thermo-step { width:40px; height:40px; font-size:22px; padding:0; }
.thermo-mode.is-selected { background:linear-gradient(180deg,#4778C8,#315EAA); border-color:#77A4EE; color:#fff; }
.home-component[data-home-id="climate"], .home-component[data-home-id="security"], .home-component[data-home-id="hsm"], .home-component[data-home-id="lighting"], .home-component[data-home-id="audio"] { cursor:pointer; }
.home-editing .home-component[data-home-id] { cursor:default; }
.ent-section-title { font-size:20px; font-weight:700; margin:18px 0 12px; }
.ent-summary { color:#AAB4C8; font-size:14px; margin:-6px 0 12px; }
.ent-room-title { font-size:16px; font-weight:700; color:#D8E2F2; margin:16px 0 8px; }
.app-launch-grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(150px,1fr)); gap:12px; }
.app-tile { display:flex; flex-direction:column; align-items:center; justify-content:center; gap:9px; min-height:100px; padding:14px; border-radius:14px; border:1px solid #33425F; background:#1D2740; color:#F3F6FC; font-size:16px; font-weight:700; text-decoration:none; text-align:center; cursor:pointer; -webkit-tap-highlight-color:transparent; }
.app-tile:active { background:#263D5B; }
.app-tile-badge { display:flex; align-items:center; justify-content:center; width:42px; height:42px; border-radius:50%; background:#2E4A78; font-size:20px; }
.ent-apps-panel { margin:0 0 14px; padding:12px; border-radius:14px; border:1px solid #33425F; background:#18213A; }
.ent-apps-head { display:flex; justify-content:space-between; align-items:center; gap:10px; margin-bottom:10px; flex-wrap:wrap; }
.ent-apps-head > div { display:flex; gap:8px; }
.home-component > .app-tile { width:100%; height:100%; box-sizing:border-box; container-type:size; padding:6px; gap:0; overflow:hidden; }
.home-component > .app-tile .app-tile-badge { width:36cqmin; height:36cqmin; font-size:19cqmin; }
.home-component > .app-tile .app-tile-label { font-size:clamp(11px,12cqmin,44px); margin-top:6cqmin; line-height:1.1; }
.home-editing .app-tile { pointer-events:none; }
.home-layout-grid > .empty { grid-column:1 / -1; }
.app-edit-list { display:flex; flex-direction:column; gap:10px; }
.app-edit-row { display:flex; flex-wrap:wrap; gap:8px; align-items:center; padding:10px; border-radius:12px; border:1px solid #33425F; background:#1D2740; }
.app-edit-input { flex:1 1 180px; min-width:0; padding:9px 10px; border-radius:8px; border:1px solid #3A4A6B; background:#121A2B; color:#F3F6FC; font-size:14px; }
.room-dashboard-grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(265px,1fr)); gap:14px; align-items:stretch; }
.room-device-card { display:flex; flex-direction:column; min-height:158px; padding:16px; border-radius:19px; }
.room-device-card .device-top { min-height:40px; }
.room-device-card .device-heading { gap:10px; }
.room-device-card .device-icon { width:39px; height:39px; flex-basis:39px; }
.room-device-card .device-name { font-size:14px; }
.room-device-card .device-category { display:none; }
.room-device-card .state-list { margin-top:15px; gap:7px; }
.room-device-card .state-chip { padding:6px 9px; border-radius:9px; font-size:10.5px; }
.room-device-card .live-controls { margin-top:auto; padding-top:12px; }
.room-device-card .live-controls .detail-heading { display:none; }
.room-device-card .device-toggle { border:0; margin:0; padding:0; width:auto; flex:0 0 auto; }
.device-toggle { display:flex; align-items:center; justify-content:flex-end; gap:10px; width:100%; padding:3px 0 1px; }
.device-toggle-label { color:#9EADC3; font-size:11px; font-weight:600; margin-right:auto; }
.toggle-switch { position:relative; width:46px; height:25px; flex:0 0 46px; border:1px solid rgba(147,166,193,.25); border-radius:20px; background:#343A46; cursor:pointer; transition:background .18s,border-color .18s; }
.toggle-switch:after { content:""; position:absolute; top:3px; left:3px; width:17px; height:17px; border-radius:50%; background:#E7EDF6; box-shadow:0 1px 4px rgba(0,0,0,.28); transition:transform .18s; }
.toggle-switch.is-on { background:#527FE2; border-color:#6F99F2; }
.toggle-switch.is-on:after { transform:translateX(21px); background:#fff; }
.toggle-switch:disabled { opacity:.55; cursor:wait; }
.room-device-card .live-control-row { padding:4px 0; }
.range-control-row { display:flex; flex-direction:column; align-items:stretch; gap:7px; width:100%; }
.range-control-heading { display:flex; align-items:center; justify-content:space-between; gap:10px; color:#B9C7DA; font-size:10.5px; font-weight:600; }
.range-control-heading span:last-child { color:#E7EFFB; font-variant-numeric:tabular-nums; }
.dashboard-range { width:100%; height:8px; margin:0; accent-color:#6F9BFA; cursor:pointer; }
.dashboard-range:disabled { opacity:.55; cursor:wait; }
.range-feedback { min-height:0; font-size:10px; color:#AAB9D0; }
.range-feedback:empty { display:none; }
.room-device-card .live-control-row .small-button { padding:7px 12px; }
.fan-speed-row { align-items:center; }
.fan-speed-label { color:#AEBBD0; font-size:12px; margin-right:3px; }
.fan-speed-button.is-selected { background:linear-gradient(180deg,#4778C8,#315EAA); border-color:#77A4EE; box-shadow:0 0 0 1px rgba(119,164,238,.2); }
.room-device-card .live-controls:not(:has(.live-control-row, .thermostat-control)) { display:none; }
.state-meter { margin-top:13px; }
.state-meter-head { display:flex; justify-content:space-between; gap:8px; color:#AEB9CA; font-size:10px; margin-bottom:6px; }
.state-meter-track { height:9px; border-radius:20px; overflow:hidden; background:#242A35; }
.state-meter-fill { height:100%; border-radius:20px; background:linear-gradient(90deg,#385EAA,#6F9BFA); box-shadow:0 0 12px rgba(92,139,236,.20); }
@media(max-width:900px) { .room-dashboard-grid { grid-template-columns:repeat(auto-fill,minmax(230px,1fr)); } }
@media(max-width:560px) { .room-dashboard-grid { grid-template-columns:1fr; gap:11px; } .room-device-card { min-height:130px; } }

details {
    border-top:1px solid #39465C;
}

summary {
    padding:12px 18px;
    color:#91B8F4;
    font-size:12px;
    cursor:pointer;
    list-style:none;
}

summary::-webkit-details-marker { display:none; }

summary:after {
    content:"+";
    float:right;
    font-size:16px;
}

details[open] summary:after { content:"−"; }

.detail-content {
    padding:0 18px 16px;
}

.detail-heading {
    font-size:11px;
    color:#AAB4C8;
    text-transform:uppercase;
    letter-spacing:.7px;
    margin:15px 0 7px;
}

.detail-text {
    color:#E0E7F1;
    font-size:11px;
    line-height:1.7;
    overflow-wrap:anywhere;
}

.empty { color:#AAB4C8; padding:15px 0; }
.org-intro { margin-bottom:16px; }
.org-create { display:flex; gap:10px; margin:16px 0; }
.action-button,.small-button { border:1px solid #48648E; background:#315EAA; color:#fff; border-radius:8px; padding:10px 14px; cursor:pointer; font-size:13px; }
.small-button { padding:8px 13px; background:linear-gradient(180deg,#3B5272,#2D405C); border-color:#536B8D; border-radius:20px; }
.room-admin { background:#252E40; border:1px solid #303C51; border-radius:12px; padding:16px; margin-bottom:12px; }
.room-admin-head { display:flex; align-items:center; justify-content:space-between; gap:10px; flex-wrap:wrap; }
.room-admin-title { font-weight:700; font-size:15px; }
.room-actions { display:flex; gap:6px; flex-wrap:wrap; }
.room-devices { margin-top:13px; border-top:1px solid #39465C; padding-top:12px; }
.placement-row { display:flex; align-items:center; justify-content:space-between; gap:10px; padding:8px 0; border-bottom:1px solid #303C51; font-size:13px; }
.add-placement { display:flex; gap:8px; margin-top:12px; }
.add-placement select { flex:1; min-width:0; }
.org-input { background:#192436; color:white; border:1px solid #465670; border-radius:6px; padding:7px; max-width:240px; }
.room-muted { color:#E2B96F; font-size:11px; }
.control-overlay { position:fixed; inset:0; background:rgba(0,0,0,.72); z-index:1000; display:flex; align-items:center; justify-content:center; padding:18px; }
.control-panel { width:min(760px,100%); max-height:90vh; overflow:auto; background:#202A3B; border:1px solid #465670; border-radius:14px; padding:20px; box-shadow:0 18px 60px rgba(0,0,0,.45); }
.control-panel h2 { margin:0 0 6px; font-size:21px; }
.control-intro { color:#AAB4C8; font-size:13px; margin-bottom:16px; }
.control-row { display:grid; grid-template-columns:26px minmax(100px,1fr) minmax(130px,1.2fr) auto; align-items:center; gap:9px; padding:9px 0; border-bottom:1px solid #39465C; }
.control-row input[type=text] { width:100%; min-width:0; background:#192436; color:white; border:1px solid #465670; border-radius:6px; padding:8px; }
.control-command { font-weight:600; font-size:13px; overflow-wrap:anywhere; }
.control-params { color:#AAB4C8; font-size:11px; }
.mirror-option { display:flex; align-items:center; gap:9px; color:#D8E2F2; font-size:13px; margin:0 0 15px; }
.live-controls { border-top:1px solid rgba(128,151,183,.12); margin-top:11px; padding-top:8px; }
.live-control-row { display:flex; align-items:center; flex-wrap:wrap; gap:8px; padding:4px 0; }
.live-control-label { min-width:115px; font-size:13px; font-weight:600; }
.control-argument { width:145px; max-width:100%; background:#192436; color:white; border:1px solid #465670; border-radius:6px; padding:8px; }
.command-feedback { color:#AAB4C8; font-size:11px; }
.control-footer { display:flex; justify-content:flex-end; gap:8px; margin-top:18px; }
@media(max-width:600px) { .control-row { grid-template-columns:24px 1fr auto; } .control-row input[type=text] { grid-column:2 / 4; } }
@media(max-width:700px) { .org-create,.add-placement { flex-direction:column; } .org-create .search { width:100%; } }

.lighting-room-grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(250px,1fr)); gap:14px; }
.lighting-room-card { min-width:0; }
.lighting-room-head { display:flex; align-items:center; justify-content:space-between; gap:10px; }
.lighting-room-link { background:none; border:0; color:#F2F5FA; font-size:17px; font-weight:700; text-align:left; padding:0; cursor:pointer; }
.lighting-room-link:hover { color:#8DB8FF; }
.lighting-count { color:#AAB4C8; font-size:12px; white-space:nowrap; }
.lighting-status { color:#D7E2F2; font-size:14px; margin:12px 0; }
.lighting-actions { display:flex; gap:8px; }
.lighting-actions button { flex:1; }
.hidden { display:none !important; }

@media(max-width:700px) {
    .content { padding:20px 15px; }
    h1 { font-size:23px; }
    .device-top { align-items:center; }
    .device { padding:13px 14px; border-radius:14px; }
    .device-name { font-size:15px; }
    .header { gap:10px; }
    .header-datetime { max-width:46%; white-space:normal; }
}
</style>
</head>

<body>
<div class="app">

<div class="drawer-backdrop" id="drawerBackdrop"></div>
<aside class="sidebar" id="navigationDrawer" aria-hidden="true">
    <div class="drawer-heading">
        <div class="brand">HOME<br>DASHBOARD</div>
        <button class="drawer-close" id="closeDrawer" type="button" aria-label="Close navigation">×</button>
    </div>
    <nav aria-label="Dashboard navigation">
        <div class="nav-item active" data-page="home" tabindex="0">Home</div>
        <div class="nav-item" data-page="favorites" tabindex="0">Favorites</div>
        <div class="nav-item" data-page="calendar" tabindex="0">Family Calendar</div>
        <div class="nav-section-label">Rooms</div>
        <div id="roomDashboardNav"></div>
        <div class="nav-section-label">Features</div>
        <div class="nav-item" data-page="lighting" tabindex="0">Lighting</div>
        <div class="nav-item" data-page="entertainment" tabindex="0">Media &amp; Apps</div>
        <div class="nav-item" data-page="climate" tabindex="0">Climate</div>
        <div class="nav-item" data-page="security" tabindex="0">Security</div>
        <div id="adminNav" class="hidden">
        <div class="nav-section-label">Admin</div>
        <div class="nav-item" data-page="rooms" tabindex="0">Manage Rooms</div>
        <div class="nav-item" data-page="inventory" tabindex="0">Device Inventory</div>
        <div class="nav-item" data-page="settings" tabindex="0">Settings</div>
        </div>
    </nav>
</aside>

<main class="content">

    <div class="header">
        <div class="header-left">
            <button class="hamburger-button" id="openDrawer" type="button" aria-label="Open dashboard navigation" aria-expanded="false">
                <span></span><span></span><span></span>
            </button>
            <div>
                <h1 id="pageTitle">Home</h1>
                <div class="subtitle" id="pageSubtitle" style="display:none"></div>
            </div>
        </div>
        <div class="header-datetime" id="homeDateTime">Loading date and time...</div>
    </div>

    <section id="homePage">
        <div class="section-title">Home at a Glance</div>
        <div id="homeVisualEditToolbar" class="home-visual-edit-toolbar hidden"><span>Editing Home layout · Drag tiles to move, use ↘ to resize</span><div><button id="homeVisualAutoFit" class="small-button" type="button">Auto-fit Sizes</button><button id="homeVisualManageGroups" class="small-button" type="button">Manage Groups</button><button id="homeVisualEditCancel" class="small-button" type="button">Cancel</button><button id="homeVisualEditSave" class="action-button" type="button">Save Layout</button></div></div>
        <div id="homeLayoutContainer" class="home-layout-grid">
            <div class="home-component" data-home-id="statusline"><div class="card statusline-card"><div id="homeStatusLine" class="status-pills">Loading status...</div></div></div>
            <div class="home-component" data-home-id="lighting"><div class="card"><div class="card-title">Lighting</div><div class="card-value" id="glanceLighting">--</div><div class="card-detail" id="glanceLightingDetail">Reading live switch states</div></div></div>
            <div class="home-component" data-home-id="audio"><div class="card"><div class="card-title">Entertainment</div><div class="card-value" id="glanceAudio">--</div><div class="card-detail" id="glanceAudioDetail">Reading music player states</div></div></div>
            <div class="home-component" data-home-id="climate"><div class="card"><div class="card-title">Climate</div><div class="card-value" id="glanceClimate">--</div><div class="card-detail" id="glanceClimateDetail">Reading current temperatures</div></div></div>
            <div class="home-component" data-home-id="security"><div class="card"><div class="card-title">Security</div><div class="card-value" id="glanceSecurity">--</div><div class="card-detail" id="glanceSecurityDetail">Reading locks and sensors</div></div></div>
            <div class="home-component" data-home-id="weather"><div class="card weather-card">
                <div class="card-title">Local Weather</div><div class="weather-current"><div class="weather-icon" id="weatherIcon">--</div><div><div class="card-value" id="weatherTemperature">--</div><div class="card-detail" id="weatherConditions">Loading weather...</div></div></div>
                <div class="card-detail" id="weatherFeelsLike">Feels like --</div><div class="weather-range" id="weatherTodayRange">Today: --° / --°</div><div class="weather-forecast" id="weatherForecast"></div><div class="weather-updated" id="weatherUpdated">Using Hubitat location</div>
            </div></div>
            <div class="home-component" data-home-id="radar"><div class="card weather-radar-card"><div class="card-title">Weather Radar</div><div class="radar-toolbar"><button id="radarPrevious" class="small-button" type="button">‹</button><button id="radarPlay" class="small-button" type="button">▶ Play</button><button id="radarNext" class="small-button" type="button">›</button><span id="radarTimestamp" class="weather-updated">Loading radar...</span></div><div id="weatherRadarMap" class="weather-radar-map"><div class="empty">Loading local radar...</div></div><div class="weather-updated">Radar data by <a href="https://www.rainviewer.com/" target="_blank" rel="noopener">RainViewer</a> · Map © OpenStreetMap</div></div></div>
            <div class="home-component" data-home-id="agenda"><div class="card agenda-card"><div class="card-title">Today</div><div class="card-detail" id="homeAgendaSummary">Upcoming events from your family calendar</div><div id="homeAgendaEvents" class="agenda-frame empty">Calendar will appear here after the connection is configured.</div></div></div>
            <div class="home-component" data-home-id="calendar"><div class="card" id="homeCalendarCard"><div class="card-title">Family Calendar</div><div class="card-detail" id="homeCalendarSummary">Choose your Calendar View 2.0 device in Settings to connect your family calendar.</div><div id="homeCalendarEvents" class="empty">Calendar will appear here after the connection is configured.</div></div></div>
            <div class="home-component" data-home-id="connection"><div class="card"><div class="card-title">Hubitat Connection</div><div class="card-value status" id="connection">Connecting...</div><div class="card-detail" id="hubVersion">Checking connection</div><span id="hubStatus" class="hidden">--</span></div></div>
            <div class="home-component" data-home-id="rooms"><div class="card"><div class="card-title">Rooms</div><div class="card-value" id="roomCount">--</div><div class="card-detail" id="roomCountDetail">Rooms with devices</div></div></div>
            <div class="home-component" data-home-id="devices"><div class="card"><div class="card-title">Devices</div><div class="card-value" id="deviceCount">--</div><div class="card-detail">Authorized dashboard devices</div></div></div>
            <div class="home-component" data-home-id="mode"><div class="card"><div class="card-title">Current Mode</div><div class="card-value" id="currentMode">--</div><div class="card-detail">Hubitat location mode</div></div></div>
            <div class="home-component" data-home-id="hsm"><div class="card"><div class="card-title">Safety Monitor</div><div class="card-value" id="hsmStatus">--</div><div class="card-detail" id="hsmDetail">Reading Hubitat Safety Monitor</div></div></div>
            <div class="home-component" data-home-id="quickControls"><div class="card"><div class="card-title">Quick Controls</div><div id="homeQuickControls"><div class="empty">Add devices to Quick Controls from Device Inventory.</div></div></div></div>
        </div>
    </section>

    <section id="roomsPage" class="hidden">
        <div class="card org-intro">
            <div class="card-title">Dashboard Organization</div>
            <div class="card-detail">Changes here affect only this Dashboard. Hubitat room assignments, devices, drivers and automations are not changed.</div>
        </div>
        <div class="org-create">
            <input id="newRoomName" class="search" type="text" maxlength="50" placeholder="New dashboard room name...">
            <button id="createRoomButton" class="action-button">＋ Create Room</button>
        </div>
        <div id="roomList"><div class="empty">Loading dashboard rooms...</div></div>
    </section>

    <section id="lightingPage" class="hidden">
        <div class="card org-intro">
            <div class="card-title">Room Lighting</div>
            <div class="card-detail">Choose which devices appear here using the “Show on Lighting Dashboard” setting in Device Inventory. Counts and status update automatically.</div>
        </div>
        <div id="lightingRoomList" class="lighting-room-grid"><div class="empty">Loading room lighting...</div></div>
    </section>

    <section id="roomDashboardPage" class="hidden">
        <div id="roomVisualEditToolbar" class="home-visual-edit-toolbar hidden"><span>Editing dashboard layout · Drag tiles to move, use ↘ to resize</span><div><button id="roomVisualAutoFit" class="small-button" type="button">Auto-fit Sizes</button><button id="roomVisualEditCancel" class="small-button" type="button">Cancel</button><button id="roomVisualEditSave" class="action-button" type="button">Save Layout</button></div></div>
        <div id="roomDashboardContent" class="home-layout-grid"></div>
    </section>

    <section id="climatePage" class="hidden">
        <div id="climateEditToolbar" class="home-visual-edit-toolbar hidden"><span>Editing Climate · Drag tiles to move, use ↘ to resize</span><div><button id="climateAutoFit" class="small-button" type="button">Auto-fit Sizes</button><button id="climateEditCancel" class="small-button" type="button">Cancel</button><button id="climateEditSave" class="action-button" type="button">Save Layout</button></div></div>
        <div id="climateSummary" class="ent-summary"></div>
        <div id="climateGrid" class="home-layout-grid"></div>
    </section>

""" +
        """    <div id="screensaver" class="screensaver hidden" aria-hidden="true">
        <img id="ssImgA" class="ss-img" alt="">
        <img id="ssImgB" class="ss-img" alt="">
        <div class="ss-shade"></div>
        <div id="ssOverlay" class="ss-overlay ss-centered"><div id="ssTime" class="ss-time"></div><div id="ssDate" class="ss-date"></div><div id="ssTemp" class="ss-temp"></div></div>
    </div>

    <section id="calendarPage" class="hidden">
        <div class="card">
            <div class="card-title">Family Calendar</div>
            <div class="card-detail" id="calendarPageSummary"></div>
            <div id="calendarPageEvents" class="empty">Calendar will appear here after the connection is configured.</div>
        </div>
    </section>

    <section id="securityPage" class="hidden">
        <div id="securityEditToolbar" class="home-visual-edit-toolbar hidden"><span>Editing Security · Drag tiles to move, use ↘ to resize</span><div><button id="securityAutoFit" class="small-button" type="button">Auto-fit Sizes</button><button id="securityEditCancel" class="small-button" type="button">Cancel</button><button id="securityEditSave" class="action-button" type="button">Save</button></div></div>
        <div id="securityEditPanel" class="card hidden">
            <div class="card-title">Security settings</div>
            <div id="securityEditBody"></div>
        </div>
        <div id="securityGrid" class="home-layout-grid"></div>
    </section>

    <section id="favoritesPage" class="hidden">
        <div id="favoritesEditToolbar" class="home-visual-edit-toolbar hidden"><span>Editing Favorites · Drag tiles to move, use ↘ to resize</span><div><button id="favoritesAutoFit" class="small-button" type="button">Auto-fit Sizes</button><button id="favoritesEditCancel" class="small-button" type="button">Cancel</button><button id="favoritesEditSave" class="action-button" type="button">Save</button></div></div>
        <div id="favoritesEditPanel" class="card hidden">
            <div class="card-title">Favorites shortcuts</div>
            <div style="display:flex;gap:10px;flex-wrap:wrap;margin-bottom:8px;"><button id="favoritesAddMode" class="small-button" type="button">Add Mode Shortcut</button><button id="favoritesAddRule" class="small-button" type="button">Add Rule Shortcut</button><button id="favoritesAddDevice" class="small-button" type="button">Add Device Favorite</button></div>
            <div id="favoritesEditBody"></div>
        </div>
        <div id="favoritesGrid" class="home-layout-grid"></div>
    </section>

    <section id="entertainmentPage" class="hidden">
        <div id="entertainmentEditToolbar" class="home-visual-edit-toolbar hidden"><span>Editing Media &amp; Apps · Drag tiles to move, use ↘ to resize</span><div><button id="entertainmentManageApps" class="small-button" type="button">Manage Apps</button><button id="entertainmentAutoFit" class="small-button" type="button">Auto-fit Sizes</button><button id="entertainmentEditCancel" class="small-button" type="button">Cancel</button><button id="entertainmentEditSave" class="action-button" type="button">Save Layout</button></div></div>
        <div id="entertainmentAppsPanel" class="ent-apps-panel hidden">
            <div class="ent-apps-head"><strong>Launcher apps</strong><div><button id="entertainmentAddApp" class="small-button" type="button">Add App</button><button id="entertainmentAppsDone" class="small-button" type="button">Done</button></div></div>
            <div id="entertainmentAppsList" class="app-edit-list"></div>
        </div>
        <div id="entertainmentSummary" class="ent-summary"></div>
        <div id="entertainmentGrid" class="home-layout-grid"></div>
    </section>

    <section id="settingsPage" class="hidden">
        <div class="card" style="margin-bottom:16px;">
            <div class="card-title">Screensaver</div>
            <div class="card-detail">Turn it on and choose the style, photos and night hours in the Hubitat app settings under Screensaver. Use this to see how it looks now.</div>
            <div style="margin-top:12px;"><button id="previewScreensaver" class="small-button" type="button">Preview Screensaver</button></div>
        </div>
        <div class="card">
            <div class="card-title">Family Calendar Connection</div>
            <div class="card-detail">Select the existing Calendar View 2.0 device. It is discovered by its Switch capability; choose the calendar device from the list. This selection is saved with this dashboard and can be changed anytime.</div>
            <div style="display:flex;gap:10px;flex-wrap:wrap;margin-top:16px;">
                <select class="filter" id="calendarDeviceSelect" style="min-width:280px;flex:1;"><option value="">Loading calendar devices...</option></select>
                <button class="action-button" id="saveCalendarDevice">Save Calendar Device</button>
            </div>
            <div class="card-detail" id="calendarSettingsFeedback" style="margin-top:12px;">No calendar device selected.</div>
        </div>
        <div class="card" style="margin-top:16px;">
            <div class="card-title">Dashboard Configuration</div>
            <div class="card-detail">Your rooms, device placements, control labels and settings remain stored in this existing Home Dashboard instance.</div>
        </div>
    </section>

    <section id="inventoryPage" class="hidden">

        <div class="toolbar">
            <input class="search" id="deviceSearch"
                   type="search" placeholder="Search devices...">

            <select class="filter" id="roomFilter">
                <option value="">All Rooms</option>
            </select>

            <select class="filter" id="categoryFilter">
                <option value="">All Categories</option>
            </select>
        </div>

        <div class="card" style="margin-bottom:17px;">
            <div class="card-title">Device Inventory</div>
            <div class="card-value" id="inventoryCount">0</div>
            <div class="card-detail" id="inventoryDescription">
                Authorized devices discovered by Hubitat
            </div>
        </div>

        <div id="deviceList">
            <div class="empty">Loading devices...</div>
        </div>
    </section>

    <section id="placeholderPage" class="hidden">
        <div class="card">
            <div class="card-title" id="placeholderTitle">Coming Soon</div>
            <div class="card-detail">
                This dashboard section will be built in a future milestone.
            </div>
        </div>
    </section>

</main>
</div>

<div id="homeLayoutEditor" class="control-overlay hidden" role="dialog" aria-modal="true">
  <div class="control-panel">
    <h2>Configure Home Page</h2>
    <div class="control-intro">Show or hide cards, combine cards into groups, rename groups, and choose which cards appear inside each group. Tile position and size are set by dragging directly on the Home page. After applying changes here, press Save Layout on the Home page to keep them.</div>
        <div id="homeLayoutEditorList"></div>
    <div class="control-footer" style="justify-content:space-between;flex-wrap:wrap;">
      <div style="display:flex;gap:8px;flex-wrap:wrap;"><button id="homeGroupSelected" class="small-button">Group Selected</button><button id="homeUngroupSelected" class="small-button">Ungroup Selected</button></div>
      <div style="display:flex;gap:8px;"><button id="homeLayoutCancel" class="small-button">Cancel</button><button id="homeLayoutSave" class="action-button">Apply to Layout</button></div>
    </div>
  </div>
</div>

<div id="controlEditor" class="control-overlay hidden" role="dialog" aria-modal="true">
  <div class="control-panel">
    <h2 id="controlEditorTitle">Configure Device Controls</h2>
    <div class="control-intro">Choose which driver commands appear on this device placement and customize their dashboard labels. These settings do not rename or change Hubitat commands.</div>
    <label class="mirror-option"><input id="mirrorSettings" type="checkbox"> Mirror settings across all placements of this device</label>
    <div id="controlEditorList"></div>
    <div class="control-footer">
      <button id="controlReset" class="small-button" type="button">Reset to Defaults</button>
      <button id="controlCancel" class="small-button">Cancel</button>
      <button id="controlSave" class="action-button">Save Controls</button>
    </div>
  </div>
</div>

<script>
(function(){if(location.protocol!=="https:")return;const f=window.fetch;window.fetch=function(u,o){if(typeof u==="string"&&u.indexOf("http:")===0)u="https:"+u.slice(5);return f.call(window,u,o);};})();
const STATUS_URL = "${statusUrl}";
const DEVICES_URL = "${devicesUrl}";
const DEVICE_STATES_URL = "${apiBase}/api/device-states?access_token=${state.accessToken}";
const CONFIG_URL = "${apiBase}/api/config?access_token=${state.accessToken}";
const CONFIG_SAVE_URL = "${apiBase}/api/config/save?access_token=${state.accessToken}";
const EDIT_AUTH_URL = "${apiBase}/api/edit-auth?access_token=${state.accessToken}";
const COMMAND_URL = "${apiBase}/api/command?access_token=${state.accessToken}";
const KEYPAD_URL = "${apiBase}/api/keypad?access_token=${state.accessToken}";
const SHORTCUT_URL = "${apiBase}/api/shortcut?access_token=${state.accessToken}";
const RULES_URL = "${apiBase}/api/rules?access_token=${state.accessToken}";
const PHOTOS_URL = "${apiBase}/api/photos?access_token=${state.accessToken}";
const LIGHTING_BULK_URL = "${apiBase}/api/lighting-bulk?access_token=${state.accessToken}";
const CALENDAR_DEVICES_URL = "${calendarDevicesUrl}";
const CALENDAR_FRAME_URL = "${calendarFrameUrl}";

let dashboardRooms = [];
let dashboardDevices = [];
let pendingPowerStates = {};
let dashboardConfig = {rooms:[],placements:{},lightingDevices:[],homeLayout:[],homeLayoutLineCount:2};
let homeLayoutDraft = [];
let homeLayoutLineCountDraft = 2;
let homeVisualDraft = null;
let roomVisualDraft = null;
let emptyRoomsOpen = false;
let climateEditDraft = null;
let thermostatScale = "F";
let entertainmentEditDraft = null;
let roomVisualRoomId = null;
let homeVisualDragIndex = null;
let statusRefreshInFlight = false;
let weatherLocationKey = null;
let weatherRadarLocation = null;
let weatherRadarMap = null;
let weatherRadarFrames = [];
let weatherRadarPosition = 0;
let weatherRadarTimer = null;
let weatherRadarLayer = null;
let weatherRadarLoading = false;
let calendarDevices = [];
let activeRoomDashboardId = null;
let dashboardHomeName = "Home";

const pageNames = {
    home:"Home",
    favorites:"Favorites",
    calendar:"Family Calendar",
    rooms:"Rooms",
    lighting:"Lighting",
    entertainment:"Media & Apps",
    climate:"Climate",
    security:"Security",
    inventory:"Device Inventory",
    settings:"Settings"
};

function closeDrawer() {
    document.getElementById("navigationDrawer").classList.remove("open");
    document.getElementById("drawerBackdrop").classList.remove("open");
    document.getElementById("navigationDrawer").setAttribute("aria-hidden","true");
    document.getElementById("openDrawer").setAttribute("aria-expanded","false");
}
function openDrawer() {
    document.getElementById("navigationDrawer").classList.add("open");
    document.getElementById("drawerBackdrop").classList.add("open");
    document.getElementById("navigationDrawer").setAttribute("aria-hidden","false");
    document.getElementById("openDrawer").setAttribute("aria-expanded","true");
}
document.getElementById("openDrawer").addEventListener("click",openDrawer);
document.getElementById("closeDrawer").addEventListener("click",closeDrawer);
document.getElementById("drawerBackdrop").addEventListener("click",closeDrawer);
document.addEventListener("keydown",event=>{if(event.key==="Escape")closeDrawer();});

let homeTitlePressTimer=null;
let homeTitlePressTriggered=false;
const homeTitleElement=document.getElementById("pageTitle");
function cancelHomeTitlePress(){if(homeTitlePressTimer){clearTimeout(homeTitlePressTimer);homeTitlePressTimer=null;}}
homeTitleElement.addEventListener("pointerdown",event=>{
    if(!dashboardConfig.homeEditEnabled || !dashboardEditingAvailable())return;
    homeTitlePressTriggered=false;cancelHomeTitlePress();
    homeTitlePressTimer=setTimeout(()=>{homeTitlePressTriggered=true;homeTitlePressTimer=null;requestHomeLayoutEditAccess();},900);
});
["pointerup","pointerleave","pointercancel"].forEach(name=>homeTitleElement.addEventListener(name,cancelHomeTitlePress));
homeTitleElement.addEventListener("contextmenu",event=>{if(homeTitlePressTriggered)event.preventDefault();});
function requestHomeLayoutEditAccess(){
    if(!dashboardConfig.homeEditEnabled)return;
    const pin=prompt("Enter Home Dashboard editing PIN:");if(pin===null)return;
    const nonce=(window.crypto&&crypto.randomUUID)?crypto.randomUUID():("n"+Date.now().toString(36)+Math.random().toString(36).slice(2));
    fetch(CONFIG_SAVE_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({action:"verifyHomeEditPin",pin:String(pin),nonce:nonce})})
      .then(()=>fetch(EDIT_AUTH_URL+"&nonce="+encodeURIComponent(nonce),{cache:"no-store"}))
      .then(async r=>{const data=await r.json();if(!r.ok||!data.success)throw new Error(data.error||"Incorrect PIN.");return data;})
      .then(()=>startActiveDashboardEditMode())
      .catch(e=>alert(e.message||"Unable to verify PIN."));
}

function adminEnabled(){return !!dashboardConfig&&dashboardConfig.homeEditEnabled===true;}
function applyAdminNav(){const el=document.getElementById("adminNav");if(el)el.classList.toggle("hidden",!adminEnabled());}
function showPage(page) {
    if(window.configLoaded&&!adminEnabled()&&["rooms","inventory","settings"].indexOf(page)>=0)page="home";
    document.querySelectorAll(".nav-item").forEach(item => {
        item.classList.toggle("active",item.dataset.page===page);
    });
    closeDrawer();
    if(page!=="home" && homeVisualDraft) stopHomeVisualEditMode();
    if(roomVisualDraft && ("room:"+roomVisualRoomId)!==String(page)) stopRoomVisualEditMode();
    if(entertainmentEditDraft && page!=="entertainment") stopEntertainmentEditMode();
    if(climateEditDraft && page!=="climate") stopClimateEditMode();
    if(securityEditDraft && page!=="security") stopSecurityEditMode();
    if(favEditDraft && page!=="favorites") stopFavoritesEditMode();

    ["homePage","roomsPage","roomDashboardPage","climatePage","securityPage","favoritesPage","calendarPage","entertainmentPage","lightingPage","inventoryPage","settingsPage","placeholderPage"]
        .forEach(id => document.getElementById(id).classList.add("hidden"));

    const roomMatch=String(page).match(/^room:(.+)\$/);
    const selectedRoom=roomMatch?(dashboardConfig.rooms||[]).find(r=>String(r.id)===roomMatch[1]):null;
    document.getElementById("pageTitle").textContent =
        selectedRoom?selectedRoom.name:(page === "home" ? dashboardHomeName : (pageNames[page] || "Home"));

    if(selectedRoom) {
        document.getElementById("pageSubtitle").style.display = "block";
        activeRoomDashboardId=String(selectedRoom.id);
        document.getElementById("roomDashboardPage").classList.remove("hidden");
        document.getElementById("pageSubtitle").textContent="Room dashboard";
        renderRoomDashboard(selectedRoom);
    } else if(page==="home") {
        document.getElementById("homePage").classList.remove("hidden");
        scheduleHomeFit();
        document.getElementById("pageTitle").textContent = dashboardHomeName;
        document.getElementById("pageSubtitle").textContent = "";
        document.getElementById("pageSubtitle").style.display = "none";
    } else if(page==="climate") {
        document.getElementById("pageSubtitle").style.display = "block";
        document.getElementById("climatePage").classList.remove("hidden");
        document.getElementById("pageSubtitle").textContent = "Thermostats and fans";
        renderClimate();
    } else if(page==="calendar") {
        document.getElementById("pageSubtitle").style.display = "block";
        document.getElementById("calendarPage").classList.remove("hidden");
        document.getElementById("pageSubtitle").textContent = "Shared family calendar";
        renderCalendarSelection();
    } else if(page==="favorites") {
        document.getElementById("pageSubtitle").style.display = "block";
        document.getElementById("favoritesPage").classList.remove("hidden");
        document.getElementById("pageSubtitle").textContent = "Modes, rules and devices";
        renderFavorites();
    } else if(page==="security") {
        document.getElementById("pageSubtitle").style.display = "block";
        document.getElementById("securityPage").classList.remove("hidden");
        document.getElementById("pageSubtitle").textContent = "Locks, safety monitor and keypad";
        renderSecurity();
    } else if(page==="entertainment") {
        document.getElementById("pageSubtitle").style.display = "block";
        document.getElementById("entertainmentPage").classList.remove("hidden");
        document.getElementById("pageSubtitle").textContent = "Audio zones and media apps";
        renderEntertainment();
    } else if(page==="rooms") {
        document.getElementById("pageSubtitle").style.display = "block";
        document.getElementById("roomsPage").classList.remove("hidden");
        document.getElementById("pageSubtitle").textContent =
            "Organize rooms and device placements for this dashboard";
        loadConfig();
    } else if(page==="lighting") {
        document.getElementById("pageSubtitle").style.display = "block";
        document.getElementById("lightingPage").classList.remove("hidden");
        document.getElementById("pageSubtitle").textContent = "Room lighting overview and controls";
        renderLightingDashboard();
    } else if(page==="settings") {
        document.getElementById("pageSubtitle").style.display = "block";
        document.getElementById("settingsPage").classList.remove("hidden");
        document.getElementById("pageSubtitle").textContent = "Configure dashboard connections";
        loadCalendarDevices();
    } else if(page==="inventory") {
        document.getElementById("pageSubtitle").style.display = "block";
        document.getElementById("inventoryPage").classList.remove("hidden");
        document.getElementById("pageSubtitle").textContent =
            "Authorized devices and capabilities";
    } else {
        document.getElementById("pageSubtitle").style.display = "block";
        document.getElementById("placeholderPage").classList.remove("hidden");
        document.getElementById("placeholderTitle").textContent =
            pageNames[page] || "Coming Soon";
        document.getElementById("pageSubtitle").textContent =
            "Dashboard section";
    }
}

document.querySelectorAll(".nav-item").forEach(item => {
    item.addEventListener("click",() => showPage(item.dataset.page));
    item.addEventListener("keydown",event=>{
        if(event.key==="Enter"||event.key===" "){event.preventDefault();showPage(item.dataset.page);}
    });
});

function renderRoomDashboardNavigation(){
    const nav=document.getElementById("roomDashboardNav");
    if(!nav)return;
    nav.replaceChildren();
    const navRooms=visibleDashboardRooms(),navLabels=roomNavLabels(navRooms);
    navRooms.forEach(room=>{
        const item=document.createElement("div");
        item.className="nav-item";
        item.dataset.page="room:"+String(room.id);
        item.tabIndex=0;
        item.textContent=navLabels[room.id]||room.name;
        item.addEventListener("click",()=>showPage(item.dataset.page));
        item.addEventListener("keydown",event=>{if(event.key==="Enter"||event.key===" "){event.preventDefault();showPage(item.dataset.page);}});
        nav.appendChild(item);
    });
}

function prettyWords(raw){
    const t=String(raw||"").replace(/([a-z])([A-Z])/g,(m,a,b)=>a+" "+b).replace(/_/g," ").trim();
    return t?t.charAt(0).toUpperCase()+t.slice(1):"";
}
function prettyCommand(name){return prettyWords(name).replace(/^Set /,"");}
function controlLabelText(control){
    const l=String(control.label||"").trim();
    return (l&&l!==control.command)?l:prettyCommand(control.command);
}
const ICON_PATHS={
    bulb:["M9 18h6","M10 21h4","M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z"],
    thermometer:["M14 14.8V5a2 2 0 0 0-4 0v9.8a4 4 0 1 0 4 0z"],
    flame:["M12 3c1 3.5 5 5.5 5 10a5 5 0 0 1-10 0c0-2 1-3.5 2.5-4.5C9.5 10.5 11 8 12 3z"],
    snow:["M12 2v20","M4.2 7l15.6 10","M19.8 7L4.2 17","M9 4l3 2 3-2","M9 20l3-2 3 2"],
    lock:["M6 11h12v9H6z","M8 11V8a4 4 0 0 1 8 0v3"],
    music:["M9 18V5l11-2v13","M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0z","M20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"],
    camera:["M3 7h12v10H3z","M15 11l6-3v8l-6-3"],
    motion:["M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8z","M4 12h2","M18 12h2","M12 4v2","M12 18v2"],
    door:["M6 3h12v18H6z","M14 12h.01"],
    plug:["M9 3v5","M15 3v5","M7 8h10v4a5 5 0 0 1-10 0z","M12 17v4"],
    device:["M5 5h14v14H5z","M12 12h.01"]
};
function svgIcon(name){
    const svg=document.createElementNS("http://www.w3.org/2000/svg","svg");
    svg.setAttribute("viewBox","0 0 24 24");svg.setAttribute("width","22");svg.setAttribute("height","22");svg.setAttribute("fill","none");
    svg.setAttribute("stroke","currentColor");svg.setAttribute("stroke-width","1.9");svg.setAttribute("stroke-linecap","round");svg.setAttribute("stroke-linejoin","round");
    (ICON_PATHS[name]||ICON_PATHS.device).forEach(d=>{const p=document.createElementNS("http://www.w3.org/2000/svg","path");p.setAttribute("d",d);svg.appendChild(p);});
    return svg;
}
function deviceIconName(device){
    const caps=(device.capabilities||[]).map(c=>String(c).toLowerCase());
    const category=categoryFor(device);
    if(caps.includes("musicplayer")||category==="Audio")return "music";
    if(caps.includes("thermostat")||category==="Climate")return "thermometer";
    if(caps.includes("videocamera")||category==="Cameras")return "camera";
    if(caps.includes("lock")||category==="Security")return "lock";
    if(caps.includes("contactsensor"))return "door";
    if(caps.includes("motionsensor")||caps.includes("temperaturesensor")||caps.includes("humiditymeasurement")||caps.includes("illuminance")||category==="Sensors")return "motion";
    if(caps.includes("colorcontrol")||caps.includes("colortemperature")||caps.includes("switchlevel")||category==="Lighting")return "bulb";
    if(category==="Switches")return "plug";
    return "device";
}
function updateStatusLine(){
    const el=document.getElementById("homeStatusLine");if(!el)return;
    const chips=[];
    const locks=lockDevices();
    if(locks.length){
        const unlocked=locks.filter(d=>String((d.states||{}).lock||"").toLowerCase()!=="locked").length;
        chips.push(unlocked?["warn",unlocked+(unlocked===1?" door unlocked":" doors unlocked")]:["ok","All doors locked"]);
    }
    const hsm=String(window.lastHsmStatus||"");
    if(hsm)chips.push([hsm.toLowerCase().startsWith("armed")?"ok":"","Alarm: "+prettyWords(hsm)]);
    const contacts=dashboardDevices.filter(d=>hasCapName(d,"contactsensor"));
    if(contacts.length){
        const open=contacts.filter(d=>String((d.states||{}).contact||"").toLowerCase()==="open").length;
        chips.push(open?["warn",open+(open===1?" window or door open":" windows or doors open")]:["ok","Everything closed"]);
    }
    if(window.currentModeName)chips.push(["","Mode: "+window.currentModeName]);
    el.replaceChildren();
    chips.forEach(c=>{const s=document.createElement("span");s.className="status-pill"+(c[0]?" is-"+c[0]:"");s.textContent=c[1];el.appendChild(s);});
    if(!chips.length)el.textContent="Loading status...";
}
function deviceIconFor(device){
    const caps=(device.capabilities||[]).map(c=>String(c).toLowerCase());
    const category=categoryFor(device);
    if(isFanDevice(device))return "🪭";
    if(caps.includes("musicplayer"))return "♫";
    if(caps.includes("thermostat"))return "❄";
    if(caps.includes("videocamera"))return "▣";
    if(caps.includes("lock"))return "▤";
    if(caps.includes("motionsensor")||caps.includes("contactsensor")||caps.includes("temperaturesensor")||caps.includes("humiditymeasurement")||caps.includes("illuminance"))return "◉";
    if(caps.includes("colorcontrol")||caps.includes("colortemperature")||caps.includes("switchlevel"))return "☼";
    if(category==="Lighting")return "☼";
    if(category==="Audio")return "♫";
    if(category==="Climate")return "❄";
    if(category==="Security")return "▤";
    if(category==="Cameras")return "▣";
    if(category==="Sensors")return "◉";
    if(category==="Switches")return "◉";
    return "◆";
}

function humanStateLabel(key,value){
    const labels={switch:"Power",level:"Brightness",color:"Color",colorTemperature:"White temperature",temperature:"Temperature",humidity:"Humidity",motion:"Motion",contact:"Contact",presence:"Presence",lock:"Lock",thermostatMode:"Mode",thermostatFanMode:"Fan",securityKeypad:"Keypad",thermostatOperatingState:"Heating / cooling",heatingSetpoint:"Heat setpoint",coolingSetpoint:"Cool setpoint",mute:"Audio",volume:"Volume",trackDescription:"Now playing",battery:"Battery",water:"Water",power:"Power draw",energy:"Energy"};
    let val=String(value);
    if(["thermostatMode","thermostatFanMode","thermostatOperatingState","lock","securityKeypad"].indexOf(key)>=0)val=prettyWords(val);
    if(key==="switch") val=String(value).toLowerCase()==="on"?"On":"Off";
    if(key==="motion"||key==="contact"||key==="presence"||key==="mute") val=val.replace(/^(active|inactive|open|closed|present|not present|muted|unmuted)\$/i,v=>v.charAt(0).toUpperCase()+v.slice(1));
    if(key==="level"||key==="volume"||key==="humidity"||key==="battery") val=val.replace(/%?\$/,"%" );
    if(key==="temperature"||key==="heatingSetpoint"||key==="coolingSetpoint") val+="°";
    if(key==="power") val+=" W";
    if(key==="energy") val+=" kWh";
    return [labels[key]||prettyWords(key),val];
}

function hasConfiguredPowerToggle(room,deviceId){
    const key=placementControlKey(room.id,deviceId);
    const mirrored=(dashboardConfig.mirrorSettings||{})[String(deviceId)]===true;
    const controls=mirrored?((dashboardConfig.sharedDeviceControls||{})[String(deviceId)]||[]):((dashboardConfig.placementControls||{})[key]||[]);
    const visible=controls.filter(c=>c.visible===true);
    return visible.some(c=>c.command==="on")&&visible.some(c=>c.command==="off");
}

function buildRoomDeviceCard(room,device){
    const card=document.createElement("div");card.className="device room-device-card";
    const top=document.createElement("div");top.className="device-top";
    const heading=document.createElement("div");heading.className="device-heading";
    const icon=document.createElement("div");icon.className="device-icon";icon.setAttribute("aria-hidden","true");
    if(isFanDevice(device)){
        const svg=document.createElementNS("http://www.w3.org/2000/svg","svg");
        svg.setAttribute("viewBox","0 0 48 48");svg.setAttribute("width","25");svg.setAttribute("height","25");svg.setAttribute("fill","none");
        svg.setAttribute("stroke","currentColor");svg.setAttribute("stroke-width","2.4");svg.setAttribute("stroke-linecap","round");svg.setAttribute("stroke-linejoin","round");
        const parts=[
            ["path",{d:"M19 5h10l-2 5h-6z"}],
            ["path",{d:"M24 10v5"}],
            ["path",{d:"M21 17c-1-5 0-10 3-13 3 3 4 8 3 13"}],
            ["path",{d:"M27 21c5-2 10-2 13 1-2 4-7 6-12 5"}],
            ["path",{d:"M22 27c-2 5-5 8-10 8-1-4 1-9 6-12"}],
            ["circle",{cx:"24",cy:"23",r:"4.2",fill:"currentColor",stroke:"none"}]
        ];
        parts.forEach(([tag,attrs])=>{const el=document.createElementNS("http://www.w3.org/2000/svg",tag);Object.entries(attrs).forEach(([k,v])=>el.setAttribute(k,v));svg.appendChild(el);});
        icon.appendChild(svg);
    } else if(isThermostatDevice(device)){
        const st=device.states||{};
        const op=String(st.thermostatOperatingState||"").toLowerCase();
        const md=String(st.thermostatMode||"").toLowerCase();
        const kind=op==="cooling"||op==="pending cool"?"cool":(op==="heating"||op==="pending heat"?"heat":(md==="cool"?"cool":((md==="heat"||md==="emergency heat")?"heat":"")));
        if(kind==="cool"){icon.appendChild(svgIcon("snow"));icon.style.color="#5ec8ff";}
        else if(kind==="heat"){icon.appendChild(svgIcon("flame"));icon.style.color="#ff9a4d";}
        else icon.appendChild(svgIcon("thermometer"));
    } else icon.appendChild(svgIcon(deviceIconName(device)));
    heading.appendChild(icon);
    const nameWrap=document.createElement("div");nameWrap.className="device-title-wrap";
    addText(nameWrap,"device-name",device.name);
    addText(nameWrap,"device-meta",categoryFor(device));
    heading.appendChild(nameWrap);
    top.appendChild(heading);
    const controls=renderPlacementControls(room,String(device.id),device);
    const primaryToggle=controls?controls.querySelector(".device-toggle"):null;
    if(primaryToggle){
        primaryToggle.classList.add("device-toggle-primary");
        const label=primaryToggle.querySelector(".device-toggle-label");if(label)label.remove();
        top.appendChild(primaryToggle);
    }
    card.appendChild(top);
    const states=device.states||{};
    if(String(states.switch||"").toLowerCase()==="on"&&deviceKind(device)==="light")card.classList.add("is-on");
    if(String(states.lock||"").toLowerCase()==="unlocked"||String(states.contact||"").toLowerCase()==="open"||String(states.motion||"").toLowerCase()==="active")card.classList.add("is-alert");
    const hasToggle=hasConfiguredPowerToggle(room,String(device.id));
    const configuredForCard=getVisiblePlacementControls(room,String(device.id));
    const hasBrightnessSlider=configuredForCard.some(c=>c.command==="setLevel");
    const hasVolumeSlider=configuredForCard.some(c=>c.command==="setVolume");
    const hasThermoControls=isThermostatDevice(device)&&["setHeatingSetpoint","setCoolingSetpoint","setThermostatMode","setThermostatFanMode"].some(n=>configuredForCard.some(c=>c.command===n));
    const hasCtl=n=>configuredForCard.some(c=>c.command===n)&&(device.commands||[]).some(c=>c.name===n);
    const hasHeatCtl=hasCtl("setHeatingSetpoint"),hasCoolCtl=hasCtl("setCoolingSetpoint"),hasModeCtl=hasCtl("setThermostatMode"),hasFanModeCtl=hasCtl("setThermostatFanMode");
    const summary=stateSummary(device).filter(pair=>pair[0]!=="switch").filter(pair=>!(pair[0]==="level"&&hasBrightnessSlider)&&!(pair[0]==="volume"&&hasVolumeSlider)).filter(pair=>!(isThermostatDevice(device)&&(["temperature","humidity","thermostatOperatingState"].indexOf(pair[0])>=0||(pair[0]==="heatingSetpoint"&&hasHeatCtl)||(pair[0]==="coolingSetpoint"&&hasCoolCtl)||(pair[0]==="thermostatMode"&&hasModeCtl)||(pair[0]==="thermostatFanMode"&&hasFanModeCtl)))).slice(0,6);
    if(states.switch!==undefined&&!hasToggle){
        const status=document.createElement("span");
        status.className="device-primary-state "+(String(states.switch).toLowerCase()==="on"?"is-on":"is-off");
        status.textContent=String(states.switch).toLowerCase()==="on"?"On":"Off";
        top.appendChild(status);
    }
    summary.forEach(pair=>{
        const key=pair[0],value=pair[1];
        const formatted=humanStateLabel(key,value);
        if((key==="level"||key==="volume")&&Number.isFinite(Number(value))){
            const meter=document.createElement("div");meter.className="state-meter";
            const head=document.createElement("div");head.className="state-meter-head";
            const label=document.createElement("span");label.textContent=formatted[0];
            const amount=document.createElement("span");amount.textContent=String(value)+"%";
            head.append(label,amount);
            const track=document.createElement("div");track.className="state-meter-track";
            const fill=document.createElement("div");fill.className="state-meter-fill";
            fill.style.width=Math.max(0,Math.min(100,Number(value)))+"%";
            track.appendChild(fill);meter.append(head,track);card.appendChild(meter);
        } else {
            const chips=card.querySelector(".state-list")||(()=>{const el=document.createElement("div");el.className="state-list";card.appendChild(el);return el;})();
            const chip=document.createElement("span");chip.className="state-chip";
            chip.textContent=formatted[0]+" · "+formatted[1];chips.appendChild(chip);
        }
    });
    if(controls){
        controls.classList.add("room-live-controls");
        if(!controls.querySelector(".live-control-row,.thermostat-control"))controls.remove();
        else card.appendChild(controls);
    }
    return card;
}
function renderRoomDashboard(room,force){
    if(roomVisualDraft&&roomVisualRoomId===String(room.id)&&!force)return;
    const target=document.getElementById("roomDashboardContent");
    if(!target)return;
    target.replaceChildren();
    const ids=(dashboardConfig.placements||{})[room.id]||[];
    const devices=ids.map(id=>dashboardDevices.find(d=>String(d.id)===String(id))).filter(Boolean);
    if(!devices.length){addText(target,"empty","No devices have been added to this room yet. Open Manage Rooms to add devices.");return;}
    const editingRoom=!!roomVisualDraft&&roomVisualRoomId===String(room.id);
    const layout=editingRoom?roomVisualDraft:normalizedRoomLayout(room);
    target.classList.toggle("home-editing",editingRoom);
    layout.forEach((item,layoutIndex)=>{
        const device=devices.find(d=>String(d.id)===String(item.id));if(!device)return;
        const card=buildRoomDeviceCardSafe(room,device);
        const tile=document.createElement("div");tile.className="home-component";tile.dataset.layoutIndex=String(layoutIndex);tile.dataset.roomDevice=String(device.id);
        tile.style.setProperty("--home-col",String(item.colSpan||2));tile.style.setProperty("--home-row",String(item.rowSpan||2));tile.style.setProperty("--home-col-start",String(item.col||1));tile.style.setProperty("--home-row-start",String(item.row||1));
        tile.appendChild(card);
        configureGridEditHandles(tile,item,{editing:editingRoom,rootId:"roomDashboardContent",rerender:()=>renderRoomDashboard(room,true)});
        target.appendChild(tile);
    });
    fitRoomTiles();
}
function renderLightingDashboard(){
    const target=document.getElementById("lightingRoomList");if(!target)return;target.replaceChildren();
    const selected=new Set((dashboardConfig.lightingDevices||[]).map(String));
    const rooms=visibleDashboardRooms();
    if(!rooms.length){addText(target,"empty","No dashboard rooms are configured yet.");return;}
    rooms.forEach(room=>{
        const placementIds=((dashboardConfig.placements||{})[room.id]||[]).map(String);
        const lights=placementIds.filter(id=>selected.has(id)).map(id=>dashboardDevices.find(d=>String(d.id)===id)).filter(d=>d&&isLightingEligible(d)&&d.attributes&&d.attributes.some(a=>String(a).toLowerCase()==="switch"));
        const on=lights.filter(d=>String((d.states||{}).switch||"").toLowerCase()==="on").length;
        const card=document.createElement("div");card.className="card lighting-room-card";
        const head=document.createElement("div");head.className="lighting-room-head";
        const link=document.createElement("button");link.className="lighting-room-link";link.textContent=room.name;link.onclick=()=>showPage("room:"+String(room.id));head.appendChild(link);
        const count=document.createElement("div");count.className="lighting-count";count.textContent=lights.length+" Lights";head.appendChild(count);card.appendChild(head);
        const status=document.createElement("div");status.className="lighting-status";status.textContent=on+" On · "+(lights.length-on)+" Off";card.appendChild(status);
        const actions=document.createElement("div");actions.className="lighting-actions";
        [ ["All On","on"],["All Off","off"] ].forEach(([label,command])=>{
            const button=document.createElement("button");button.className="small-button";button.textContent=label;button.disabled=!lights.length;
            button.onclick=()=>runLightingBulk(room.id,command,button);actions.appendChild(button);
        });
        card.appendChild(actions);target.appendChild(card);
    });
}
function runLightingBulk(roomId,command,button){
    button.disabled=true;const original=button.textContent;button.textContent="Sending...";
    fetch(LIGHTING_BULK_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({roomId:String(roomId),command:command})})
      .then(r=>r.json().then(data=>({ok:r.ok,data}))).then(result=>{if(!result.ok||!result.data.success)throw new Error(result.data.error||"Command failed");loadDevices();})
      .catch(e=>alert("Lighting command failed: "+e.message)).finally(()=>{button.disabled=false;button.textContent=original;});
}

function saveDashboardConfig(payload) {
    return fetch(CONFIG_SAVE_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(payload)})
      .then(r=>{if(!r.ok) throw new Error("HTTP "+r.status); return r.json();})
      .then(data=>{if(!data.success) throw new Error(data.error||"Save failed"); dashboardConfig=data.config; renderDashboardRoomList(); renderRoomDashboardNavigation(); renderDevices(); updateHomeGlance(); renderHomeLayout(); renderLightingDashboard(); renderEntertainment(); renderClimate(); if(activeRoomDashboardId){const room=(dashboardConfig.rooms||[]).find(r=>String(r.id)===activeRoomDashboardId);if(room)renderRoomDashboard(room);} return data;});
""" +
        """}


const DEFAULT_ENTERTAINMENT_APPS=[
    {id:"spotify",name:"Spotify",url:"https://open.spotify.com",appUrl:""},
    {id:"ytmusic",name:"YouTube Music",url:"https://music.youtube.com",appUrl:""}
];
function entertainmentApps(){return Array.isArray(dashboardConfig.entertainmentApps)?dashboardConfig.entertainmentApps:DEFAULT_ENTERTAINMENT_APPS;}
function isWebUrl(value){const v=String(value||"").trim().toLowerCase();return v.indexOf("http://")===0||v.indexOf("https://")===0;}
function audioIsPlaying(device){
    const s=device.states||{};
    const status=String(s.status||"").toLowerCase();
    if(status==="playing"||status==="buffering")return true;
    if(status==="paused")return false;
    return String(s.switch||"").toLowerCase()==="on";
}
function entertainmentPlayers(){return dashboardDevices.filter(d=>(d.capabilities||[]).some(c=>String(c).toLowerCase()==="musicplayer"));}
function entertainmentRoomFor(device){
    const rooms=(dashboardConfig.rooms||[]).slice().sort((a,b)=>(a.order||0)-(b.order||0));
    for(let i=0;i<rooms.length;i++){
        const ids=((dashboardConfig.placements||{})[rooms[i].id]||[]).map(String);
        if(ids.indexOf(String(device.id))>=0)return rooms[i];
    }
    return {id:"__unassigned__",name:"Not in a room"};
}
function normalizedEntertainmentLayout(apps,savedList){
    const clampNum=(lo,hi,v)=>Math.max(lo,Math.min(hi,v));
    const ids=apps.filter(a=>isWebUrl(a.url)).map(a=>"app:"+a.id).concat(entertainmentPlayers().map(d=>"zone:"+d.id));
    const byId=new Map((savedList||[]).map(i=>[String(i.id),i]));
    const out=[];let bottom=1;
    ids.forEach(id=>{
        const s=byId.get(id);if(!s)return;
        const colSpan=clampNum(1,6,Number(s.colSpan)||1),rowSpan=clampNum(1,12,Number(s.rowSpan)||1);
        const col=clampNum(1,7-colSpan,Number(s.col)||1),row=clampNum(1,200,Number(s.row)||1);
        out.push({id:id,row:row,col:col,colSpan:colSpan,rowSpan:rowSpan});bottom=Math.max(bottom,row+rowSpan);
    });
    let a=0,z=0;
    ids.forEach(id=>{if(byId.has(id)||id.indexOf("app:")!==0)return;out.push({id:id,col:1+(a%6),row:bottom+Math.floor(a/6),colSpan:1,rowSpan:1});a++;});
    const zoneTop=bottom+Math.ceil(a/6);
    ids.forEach(id=>{if(byId.has(id)||id.indexOf("zone:")!==0)return;out.push({id:id,col:1+(z%3)*2,row:zoneTop+Math.floor(z/3)*3,colSpan:2,rowSpan:3});z++;});
    return out;
}
function launchApp(app){
    const web=String(app.url||""),scheme=String(app.appUrl||"");
    let left=false;
    const mark=()=>{if(document.hidden)left=true;};
    document.addEventListener("visibilitychange",mark);
    window.addEventListener("pagehide",mark);
    window.location.href=scheme;
    setTimeout(()=>{
        document.removeEventListener("visibilitychange",mark);
        window.removeEventListener("pagehide",mark);
        if(left||document.hidden)return;
        const w=window.open(web,"_blank","noopener");
        if(!w)window.location.href=web;
    },1400);
}
function buildAppTile(app,editing){
    const tile=document.createElement("a");tile.className="app-tile";
    if(isWebUrl(app.url))tile.href=app.url;
    tile.target="_blank";tile.rel="noopener noreferrer";
    const badge=document.createElement("span");badge.className="app-tile-badge";badge.textContent=String(app.name||"?").charAt(0).toUpperCase();
    const label=document.createElement("span");label.className="app-tile-label";label.textContent=app.name||"";
    tile.append(badge,label);
    tile.addEventListener("click",ev=>{
        if(editing){ev.preventDefault();return;}
        if(app.appUrl){ev.preventDefault();launchApp(app);}
    });
    return tile;
}
function renderEntertainment(force){
    const target=document.getElementById("entertainmentGrid");if(!target)return;
    const editing=!!entertainmentEditDraft;
    if(editing&&!force)return;
    target.replaceChildren();
    target.classList.toggle("home-editing",editing);
    const apps=editing?entertainmentEditDraft.apps:entertainmentApps();
    const layout=editing?entertainmentEditDraft.layout:normalizedEntertainmentLayout(apps,dashboardConfig.entertainmentLayout);
    const players=entertainmentPlayers();
    const summary=document.getElementById("entertainmentSummary");
    if(summary)summary.textContent=players.length?(players.filter(audioIsPlaying).length+" playing · "+players.length+" audio zones"):"";
    layout.forEach((item,index)=>{
        const tile=document.createElement("div");tile.className="home-component";tile.dataset.layoutIndex=String(index);
        let content=null;
        if(String(item.id).indexOf("app:")===0){
            const app=apps.find(a=>"app:"+a.id===item.id);if(!app)return;
            tile.dataset.noFit="1";
            content=buildAppTile(app,editing);
        }else{
            const device=players.find(d=>"zone:"+d.id===item.id);if(!device)return;
            tile.dataset.roomDevice=String(device.id);
            content=buildRoomDeviceCardSafe(entertainmentRoomFor(device),device);
        }
        tile.style.setProperty("--home-col",String(item.colSpan||1));tile.style.setProperty("--home-row",String(item.rowSpan||1));
        tile.style.setProperty("--home-col-start",String(item.col||1));tile.style.setProperty("--home-row-start",String(item.row||1));
        tile.appendChild(content);
        configureGridEditHandles(tile,item,{editing:editing,rootId:"entertainmentGrid",rerender:()=>renderEntertainment(true)});
        target.appendChild(tile);
    });
    if(!target.children.length)addText(target,"empty","Nothing here yet. Long-press the page title, then use Manage Apps to add launcher apps. Music players appear automatically once they are authorized.");
    fitEntertainmentTiles();
}
function syncEntertainmentDraft(){
    const d=entertainmentEditDraft;if(!d)return;
    d.layout=normalizedEntertainmentLayout(d.apps,d.layout).map(i=>JSON.parse(JSON.stringify(i)));
}
function renderEntertainmentAppsList(){
    const list=document.getElementById("entertainmentAppsList");if(!list||!entertainmentEditDraft)return;
    list.replaceChildren();
    const apps=entertainmentEditDraft.apps;
    if(!apps.length){addText(list,"empty","No apps yet. Use Add App.");return;}
    apps.forEach((app,index)=>{
        const row=document.createElement("div");row.className="app-edit-row";
        [["name","Name"],["url","Web link (https://...)"],["appUrl","App link (optional, e.g. spotify://)"]].forEach(pair=>{
            const key=pair[0];
            const input=document.createElement("input");input.type="text";input.className="app-edit-input";input.placeholder=pair[1];input.value=app[key]||"";
            input.addEventListener("input",()=>{app[key]=input.value;});row.appendChild(input);
        });
        const remove=document.createElement("button");remove.type="button";remove.className="small-button";remove.textContent="Remove";
        remove.addEventListener("click",()=>{apps.splice(index,1);syncEntertainmentDraft();renderEntertainmentAppsList();renderEntertainment(true);});
        row.appendChild(remove);
        list.appendChild(row);
    });
}
function startEntertainmentEditMode(){
    if(!dashboardConfig.homeEditEnabled)return;
    const apps=entertainmentApps().map(a=>({id:a.id,name:a.name||"",url:a.url||"",appUrl:a.appUrl||""}));
    const layout=normalizedEntertainmentLayout(apps,dashboardConfig.entertainmentLayout).map(i=>JSON.parse(JSON.stringify(i)));
    entertainmentEditDraft={apps:apps,layout:layout};
    document.getElementById("entertainmentEditToolbar").classList.remove("hidden");
    renderEntertainment(true);
}
function stopEntertainmentEditMode(){
    entertainmentEditDraft=null;
    document.getElementById("entertainmentEditToolbar").classList.add("hidden");
    document.getElementById("entertainmentAppsPanel").classList.add("hidden");
    renderEntertainment(true);
}
document.getElementById("entertainmentManageApps").addEventListener("click",()=>{
    if(!entertainmentEditDraft)return;
    const panel=document.getElementById("entertainmentAppsPanel");
    panel.classList.toggle("hidden");
    if(!panel.classList.contains("hidden"))renderEntertainmentAppsList();
});
document.getElementById("entertainmentAppsDone").addEventListener("click",()=>{
    document.getElementById("entertainmentAppsPanel").classList.add("hidden");
    renderEntertainment(true);
});
document.getElementById("entertainmentAddApp").addEventListener("click",()=>{
    if(!entertainmentEditDraft)return;
    entertainmentEditDraft.apps.push({id:"app_"+Date.now().toString(36),name:"",url:"https://",appUrl:""});
    syncEntertainmentDraft();renderEntertainmentAppsList();renderEntertainment(true);
});
document.getElementById("entertainmentEditCancel").addEventListener("click",stopEntertainmentEditMode);
document.getElementById("entertainmentAutoFit").addEventListener("click",()=>{
    if(!entertainmentEditDraft)return;
    resetHomeFit("entertainmentGrid");
    const m=homeGridMetrics("entertainmentGrid");
    Array.from(m.root.children).forEach(node=>{
        const item=entertainmentEditDraft.layout[Number(node.dataset.layoutIndex)];
        if(!item||node.dataset.noFit||!node.classList.contains("home-component"))return;
        const inner=node.firstElementChild;
        node.style.alignSelf="start";
        if(inner){inner.style.height="auto";inner.style.minHeight="0";}
        const needed=Math.ceil((node.offsetHeight+m.rowGap)/(m.rowBase+m.rowGap));
        node.style.removeProperty("align-self");
        if(inner){inner.style.removeProperty("height");inner.style.removeProperty("min-height");}
        item.rowSpan=Math.max(1,Math.min(12,needed));
    });
    renderEntertainment(true);
});
document.getElementById("entertainmentEditSave").addEventListener("click",()=>{
    if(!entertainmentEditDraft)return;
    const apps=entertainmentEditDraft.apps.map(a=>({id:a.id,name:String(a.name||"").trim(),url:String(a.url||"").trim(),appUrl:String(a.appUrl||"").trim()}));
    const bad=apps.find(a=>!a.name||!isWebUrl(a.url));
    if(bad){alert("Every app needs a name and a web link starting with http:// or https:// (open Manage Apps to fix).");return;}
    const layout=entertainmentEditDraft.layout.map(i=>({id:String(i.id),row:Math.max(1,Number(i.row)||1),col:Math.max(1,Number(i.col)||1),colSpan:Math.max(1,Number(i.colSpan)||1),rowSpan:Math.max(1,Number(i.rowSpan)||1)}));
    const button=document.getElementById("entertainmentEditSave");button.disabled=true;
    saveDashboardConfig({action:"saveEntertainment",apps:apps,layout:layout})
      .then(()=>stopEntertainmentEditMode()).catch(e=>alert("Unable to save Media & Apps: "+e.message)).finally(()=>button.disabled=false);
});


function roomDeviceCount(room){
    const ids=((dashboardConfig.placements||{})[room.id]||[]).map(String);
    if(!dashboardDevices.length)return ids.length;
    return ids.filter(id=>dashboardDevices.some(d=>String(d.id)===id)).length;
}
function isEmptyHubitatRoom(room){return room.source==="hubitat"&&roomDeviceCount(room)===0;}
function roomIsVisible(room){
    if(room.hidden)return false;
    if(isEmptyHubitatRoom(room))return room.showEmpty===true;
    return true;
}
function visibleDashboardRooms(){
    return (dashboardConfig.rooms||[]).filter(roomIsVisible).slice().sort((a,b)=>(a.order||0)-(b.order||0));
}
function roomNavLabels(rooms){
    const seen={},out={};
    rooms.forEach(r=>{
        const key=String(r.name||"").trim().toLowerCase();
        seen[key]=(seen[key]||0)+1;
        out[r.id]=seen[key]>1?(r.name+" ("+seen[key]+")"):r.name;
    });
    return out;
}

""" +
        """
function buildRoomDeviceCardSafe(room,device){
    try{return buildRoomDeviceCard(room,device);}
    catch(e){
        console.error("Card error for "+(device&&device.name)+":",e);
        const card=document.createElement("div");card.className="device room-device-card";
        addText(card,"device-name",(device&&device.name)||"Device");
        addText(card,"empty","This card could not be drawn ("+(e&&e.message?e.message:"unknown error")+").");
        return card;
    }
}
function detectedKind(device){
    const caps=(device.capabilities||[]).map(c=>String(c).toLowerCase());
    if(caps.includes("fancontrol"))return "fan";
    if(caps.includes("thermostat"))return "thermostat";
    if(caps.includes("musicplayer"))return "audio";
    if(caps.includes("lock"))return "lock";
    if(caps.includes("switch")&&(caps.includes("switchlevel")||caps.includes("colorcontrol")||caps.includes("colortemperature")||caps.includes("bulb")))return "light";
    if(caps.includes("switch")||caps.includes("outlet"))return "switch";
    return "other";
}
function deviceKind(device){
    const o=(dashboardConfig.deviceTypes||{})[String(device.id)];
    return (o==="light"||o==="fan"||o==="switch")?o:detectedKind(device);
}
function isThermostatDevice(device){return deviceKind(device)==="thermostat";}
function kindLabel(kind){return {light:"Light",fan:"Fan",switch:"Switch / Outlet",thermostat:"Thermostat",audio:"Audio",lock:"Lock",other:"Other"}[kind]||kind;}
function canChangeKind(device){const k=detectedKind(device);return k==="light"||k==="fan"||k==="switch";}
function pageVisible(id){const el=document.getElementById(id);return !!el&&!el.classList.contains("hidden");}

function parseModeList(raw,fallback){
    if(!raw)return fallback;
    try{const parsed=JSON.parse(String(raw));if(Array.isArray(parsed)&&parsed.length)return parsed.map(String);}catch(e){}
    const items=String(raw).replace("[","").replace("]","").split(",").map(s=>s.trim().split('"').join("").split("'").join("")).filter(Boolean);
    return items.length?items:fallback;
}
function thermostatStep(){return thermostatScale==="C"?0.5:1;}
function sendDeviceCommand(room,deviceId,command,args){
    return fetch(COMMAND_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({roomId:String(room.id),deviceId:String(deviceId),command:command,arguments:args})})
      .then(r=>r.text().then(t=>{let data={};try{data=t?JSON.parse(t):{};}catch(e){data={};}return {ok:r.ok,data:data,status:r.status};}))
      .then(result=>{if(!result.ok||!result.data.success)throw new Error(result.data.error||("Command failed (hub returned "+(result.status||"no")+" with no details; check Hubitat Logs)"));return result;});
}
var thermoHoldUntil=0;
function buildThermostatControls(room,deviceId,device,visible){
    const has=name=>visible.some(c=>c.command===name)&&(device.commands||[]).some(c=>c.name===name);
    const used=[];
    const states=device.states||{};
    const num=v=>{const n=Number(v);return (v!==undefined&&v!==""&&Number.isFinite(n))?n:null;};
    const node=document.createElement("div");node.className="thermostat-control";
    const feedback=document.createElement("span");feedback.className="command-feedback";
    const temp=num(states.temperature);
    const head=document.createElement("div");head.className="thermo-head";
    addText(head,"thermo-current",temp===null?"--":(Math.round(temp*10)/10)+"°");
    const opState=String(states.thermostatOperatingState||"");
    if(opState)addText(head,"thermo-state",opState.charAt(0).toUpperCase()+opState.slice(1));
    const humidity=num(states.humidity);
    if(humidity!==null)addText(head,"thermo-state","Humidity "+Math.round(humidity)+"%");
    node.appendChild(head);
    const updateState=(key,value)=>{const d=dashboardDevices.find(x=>String(x.id)===String(deviceId));if(d){d.states=d.states||{};d.states[key]=String(value);}};
    [["setHeatingSetpoint","heatingSetpoint","Heat"],["setCoolingSetpoint","coolingSetpoint","Cool"]].forEach(def=>{
        if(!has(def[0]))return;
        used.push(def[0]);
        let value=num(states[def[1]]);
        const row=document.createElement("div");row.className="thermo-row";
        addText(row,"thermo-label",def[2]);
        const minus=document.createElement("button");minus.type="button";minus.className="small-button thermo-step";minus.textContent="−";minus.setAttribute("aria-label","Lower "+def[2]+" setpoint");
        const readout=document.createElement("span");readout.className="thermo-setpoint";
        const plus=document.createElement("button");plus.type="button";plus.className="small-button thermo-step";plus.textContent="+";plus.setAttribute("aria-label","Raise "+def[2]+" setpoint");
        const show=()=>{readout.textContent=value===null?"--":(Math.round(value*10)/10)+"°";};
        show();
        let timer=null;
        const bump=delta=>{
            if(value===null)value=temp===null?70:temp;
            value=Math.round((value+delta)*10)/10;show();
            thermoHoldUntil=Date.now()+2500;
            clearTimeout(timer);
            timer=setTimeout(()=>{
                feedback.textContent="Sending...";
                sendDeviceCommand(room,deviceId,def[0],[String(value)])
                  .then(()=>{feedback.textContent="";updateState(def[1],value);thermoHoldUntil=Date.now()+1500;setTimeout(()=>loadDevices(),900);})
                  .catch(e=>{feedback.textContent="Error: "+e.message;});
            },700);
        };
        minus.onclick=()=>bump(-thermostatStep());
        plus.onclick=()=>bump(thermostatStep());
        row.append(minus,readout,plus);node.appendChild(row);
    });
    const modeGroup=(command,stateKey,supportedKey,fallback,title)=>{
        if(!has(command))return;
        used.push(command);
        const modes=parseModeList(states[supportedKey],fallback);
        const current=String(states[stateKey]||"").toLowerCase();
        const row=document.createElement("div");row.className="thermo-row";
        addText(row,"thermo-label",title);
        modes.forEach(mode=>{
            const label=prettyWords(mode);
            const b=document.createElement("button");b.type="button";
            b.className="small-button thermo-mode"+(current===String(mode).toLowerCase()?" is-selected":"");
            b.textContent=label;b.setAttribute("aria-pressed",String(current===String(mode).toLowerCase()));
            b.onclick=()=>{
                row.querySelectorAll(".thermo-mode").forEach(x=>{x.disabled=true;});
                sendDeviceCommand(room,deviceId,command,[mode])
                  .then(()=>{row.querySelectorAll(".thermo-mode").forEach(x=>{x.classList.remove("is-selected");x.disabled=false;});b.classList.add("is-selected");updateState(stateKey,mode);setTimeout(()=>loadDevices(),900);})
                  .catch(e=>{row.querySelectorAll(".thermo-mode").forEach(x=>{x.disabled=false;});feedback.textContent="Error: "+e.message;});
            };
            row.appendChild(b);
        });
        node.appendChild(row);
    };
    modeGroup("setThermostatMode","thermostatMode","supportedThermostatModes",["off","heat","cool","auto"],"Mode");
    modeGroup("setThermostatFanMode","thermostatFanMode","supportedThermostatFanModes",["auto","on","circulate"],"Fan");
    node.appendChild(feedback);
    return {node:node,used:used};
}

function fitFeatureGrid(rootId,pageId){
    const root=document.getElementById(rootId);
    if(!root||!pageVisible(pageId))return;
    homeFitting=true;
    try{
        Array.from(root.children).forEach(node=>{
            if(!node.classList.contains("home-component")||node.dataset.noFit)return;
            if(node.firstElementChild)fitHomeHost(node.firstElementChild,ROOM_FIT);
        });
    }finally{
        if(homeFitObserver)homeFitObserver.takeRecords();
        homeFitting=false;
    }
}
function climateDevices(){return dashboardDevices.filter(d=>isThermostatDevice(d)||isFanDevice(d));}
function normalizedFeatureLayout(savedList,ids,sizeFor){
    const clampNum=(lo,hi,v)=>Math.max(lo,Math.min(hi,v));
    const byId=new Map((savedList||[]).map(i=>[String(i.id),i]));
    const out=[];let bottom=1;
    ids.forEach(id=>{
        const s=byId.get(id);if(!s)return;
        const colSpan=clampNum(1,6,Number(s.colSpan)||1),rowSpan=clampNum(1,12,Number(s.rowSpan)||1);
        const col=clampNum(1,7-colSpan,Number(s.col)||1),row=clampNum(1,200,Number(s.row)||1);
        out.push({id:id,row:row,col:col,colSpan:colSpan,rowSpan:rowSpan});bottom=Math.max(bottom,row+rowSpan);
    });
    let col=1,row=bottom,lineH=0;
    ids.forEach(id=>{
        if(byId.has(id))return;
        const size=sizeFor(id);
        if(col+size.colSpan-1>6){row+=lineH;col=1;lineH=0;}
        out.push({id:id,row:row,col:col,colSpan:size.colSpan,rowSpan:size.rowSpan});
        col+=size.colSpan;lineH=Math.max(lineH,size.rowSpan);
    });
    return out;
}
function climateSize(id){const d=dashboardDevices.find(x=>"dev:"+x.id===id);return d&&isThermostatDevice(d)?{colSpan:2,rowSpan:4}:{colSpan:2,rowSpan:3};}
function climateLayout(){return normalizedFeatureLayout((dashboardConfig.featureLayouts||{}).climate,climateDevices().map(d=>"dev:"+d.id),climateSize);}
function renderClimate(force){
    const target=document.getElementById("climateGrid");if(!target)return;
    const editing=!!climateEditDraft;
    if(editing&&!force)return;
    target.replaceChildren();
    target.classList.toggle("home-editing",editing);
    const devices=climateDevices();
    const layout=editing?climateEditDraft:climateLayout();
    const fans=devices.filter(isFanDevice);
    const summary=document.getElementById("climateSummary");
    if(summary)summary.textContent=devices.length?(devices.filter(isThermostatDevice).length+" thermostats · "+fans.length+" fans ("+fans.filter(d=>String((d.states||{}).switch||"").toLowerCase()==="on").length+" on)"):"";
    layout.forEach((item,index)=>{
        const device=devices.find(d=>"dev:"+d.id===item.id);if(!device)return;
        const tile=document.createElement("div");tile.className="home-component";tile.dataset.layoutIndex=String(index);tile.dataset.roomDevice=String(device.id);
        tile.style.setProperty("--home-col",String(item.colSpan||1));tile.style.setProperty("--home-row",String(item.rowSpan||1));
        tile.style.setProperty("--home-col-start",String(item.col||1));tile.style.setProperty("--home-row-start",String(item.row||1));
        tile.appendChild(buildRoomDeviceCardSafe(entertainmentRoomFor(device),device));
        configureGridEditHandles(tile,item,{editing:editing,rootId:"climateGrid",rerender:()=>renderClimate(true)});
        target.appendChild(tile);
    });
    if(!target.children.length)addText(target,"empty","No thermostats or fans found. Fans are detected by their fan capability. If a switch controls a fan, set its type to Fan under Device Inventory.");
    fitFeatureGrid("climateGrid","climatePage");
}
function startClimateEditMode(){
    if(!dashboardConfig.homeEditEnabled)return;
    climateEditDraft=climateLayout().map(i=>JSON.parse(JSON.stringify(i)));
    document.getElementById("climateEditToolbar").classList.remove("hidden");
    renderClimate(true);
}
function stopClimateEditMode(){
    climateEditDraft=null;
    document.getElementById("climateEditToolbar").classList.add("hidden");
    renderClimate(true);
}
document.getElementById("climateEditCancel").addEventListener("click",stopClimateEditMode);
document.getElementById("climateAutoFit").addEventListener("click",()=>{
    if(!climateEditDraft)return;
    resetHomeFit("climateGrid");
    const m=homeGridMetrics("climateGrid");
    Array.from(m.root.children).forEach(node=>{
        const item=climateEditDraft[Number(node.dataset.layoutIndex)];
        if(!item||!node.classList.contains("home-component"))return;
        const inner=node.firstElementChild;
        node.style.alignSelf="start";
        if(inner){inner.style.height="auto";inner.style.minHeight="0";}
        const needed=Math.ceil((node.offsetHeight+m.rowGap)/(m.rowBase+m.rowGap));
        node.style.removeProperty("align-self");
        if(inner){inner.style.removeProperty("height");inner.style.removeProperty("min-height");}
        item.rowSpan=Math.max(1,Math.min(12,needed));
    });
    renderClimate(true);
});
document.getElementById("climateEditSave").addEventListener("click",()=>{
    if(!climateEditDraft)return;
    const layout=climateEditDraft.map(i=>({id:String(i.id),row:Math.max(1,Number(i.row)||1),col:Math.max(1,Number(i.col)||1),colSpan:Math.max(1,Number(i.colSpan)||1),rowSpan:Math.max(1,Number(i.rowSpan)||1)}));
    const button=document.getElementById("climateEditSave");button.disabled=true;
    saveDashboardConfig({action:"saveFeatureLayout",feature:"climate",layout:layout})
      .then(()=>stopClimateEditMode()).catch(e=>alert("Unable to save Climate layout: "+e.message)).finally(()=>button.disabled=false);
});
document.getElementById("controlReset").addEventListener("click",()=>{
    if(!activeControlEditor)return;
    if(!confirm("Replace this placement's controls with the defaults for this device type?"))return;
    saveDashboardConfig({action:"resetPlacementControls",roomId:activeControlEditor.roomId,deviceId:activeControlEditor.deviceId}).then(()=>{closeControlEditor();}).catch(showOrgError);
});

""" +
        """var securityEditDraft=null,securityLayoutDraft=null,securityCode="",securityMessage=null;
function securitySize(id){return ({hsm:{colSpan:2,rowSpan:2},locks:{colSpan:2,rowSpan:3},keypad:{colSpan:2,rowSpan:5},contacts:{colSpan:2,rowSpan:3},motion:{colSpan:2,rowSpan:3}})[id]||{colSpan:2,rowSpan:3};}
function setSecurityMessage(text,sticky){
    securityMessage={text:text,until:Date.now()+(sticky?15000:7000)};
    renderSecurity(true);
    if(!sticky)setTimeout(()=>{if(securityMessage&&Date.now()>=securityMessage.until)renderSecurity(true);},7200);
}
function securityCfg(){return Object.assign({showHsm:true,showLocks:true,allowUnlock:false,keypadEnabled:false,showContacts:false,showMotion:false},dashboardConfig.security||{});}
function hasCapName(device,name){return (device.capabilities||[]).some(c=>String(c).toLowerCase()===name);}
function lockDevices(){return dashboardDevices.filter(d=>hasCapName(d,"lock"));}
function securityDevice(id){return dashboardDevices.find(d=>String(d.id)===String(id));}
function sendSecurityCommand(deviceId,command,args){return sendDeviceCommand({id:"__security__"},deviceId,command,args);}
function prettyStatus(raw){const t=String(raw||"").replace(/([a-z])([A-Z])/g,(m,a,b)=>a+" "+b);return t?t.charAt(0).toUpperCase()+t.slice(1):"Unknown";}
(function(){
    const targets={statusline:"security",climate:"climate",security:"security",hsm:"security",lighting:"lighting",audio:"entertainment"};
    const root=document.getElementById("homePage");
    if(!root)return;
    root.addEventListener("click",ev=>{
        if(homeVisualDraft)return;
        if(ev.target.closest&&ev.target.closest("button,a,input,select,.home-edit-move,.home-edit-resize"))return;
        const tile=ev.target.closest&&ev.target.closest(".home-component[data-home-id]");
        if(!tile)return;
        const page=targets[tile.dataset.homeId];
        if(page)showPage(page);
    });
})();
var ssPreview=false,ssActive=false,ssLast=Date.now(),ssPhotos=[],ssPhotosAt=0,ssIdx=0,ssSlideTimer=null,ssBaseline=null,ssFlip=false,ssNightShown=null,ssDriftMinute=-1;
function ssCfg(){return Object.assign({enabled:false,mode:"Clock",idleMinutes:5,slideSeconds:15,nightEnabled:true,nightStart:22,nightEnd:6,wake:true,tapWake:true,fit:"fill",hasPhotos:false},dashboardConfig.screensaver||{});}
function ssIsNight(c){
    if(!c.nightEnabled)return false;
    const h=new Date().getHours(),a=Number(c.nightStart),b=Number(c.nightEnd);
    return a>b?(h>=a||h<b):(h>=a&&h<b);
}
function ssEditing(){return !!(homeVisualDraft||roomVisualDraft||entertainmentEditDraft||climateEditDraft||securityEditDraft||favEditDraft);}
["pointerdown","keydown","touchstart","wheel"].forEach(ev=>document.addEventListener(ev,()=>{ssLast=Date.now();},{passive:true,capture:true}));
function ssShuffle(list){const a=list.slice();for(let i=a.length-1;i>0;i--){const j=Math.floor(Math.random()*(i+1));const t=a[i];a[i]=a[j];a[j]=t;}return a;}
function ssPhotoUrl(u){
    if(u.indexOf("googleusercontent.com")>=0&&u.indexOf("=")<0){
        const r=window.devicePixelRatio||1;
        return u+"=w"+Math.min(3840,Math.round(window.innerWidth*r))+"-h"+Math.min(2400,Math.round(window.innerHeight*r));
    }
    return u;
}
function ssLoadPhotos(cb){
    if(ssPhotos.length&&Date.now()-ssPhotosAt<1800000){cb();return;}
    fetch(PHOTOS_URL,{cache:"no-store"}).then(r=>r.json()).then(d=>{ssPhotos=ssShuffle(d.photos||[]);ssPhotosAt=Date.now();cb();}).catch(()=>cb());
}
function ssShowNext(){
    if(!ssPhotos.length)return;
    const a=document.getElementById("ssImgA"),b=document.getElementById("ssImgB");
    const front=ssFlip?b:a,back=ssFlip?a:b;
    const url=ssPhotoUrl(ssPhotos[ssIdx%ssPhotos.length]);ssIdx++;
    const pre=new Image();
    pre.onload=()=>{front.src=url;front.classList.add("is-visible");back.classList.remove("is-visible");ssFlip=!ssFlip;};
    pre.onerror=()=>{};
    pre.src=url;
}
function ssUpdateClock(c){
    const now=new Date();
    const t=document.getElementById("ssTime"),d=document.getElementById("ssDate"),w=document.getElementById("ssTemp");
    if(t)t.textContent=now.toLocaleTimeString([],{hour:"numeric",minute:"2-digit"});
    if(d)d.textContent=now.toLocaleDateString([],{weekday:"long",month:"long",day:"numeric"});
    const el=document.getElementById("weatherTemperature");
    const temp=el?String(el.textContent||"").trim():"";
    const cw=window.currentWeather;
    if(w)w.textContent=(temp&&temp.indexOf("--")<0)?((cw?cw.icon+"  ":"")+temp+(cw?"  "+String.fromCodePoint(183)+"  "+cw.text:"")):"";
    const box=document.getElementById("ssOverlay");
    if(box&&box.classList.contains("ss-centered")&&ssDriftMinute!==now.getMinutes()){
        ssDriftMinute=now.getMinutes();
        box.style.transform="translate("+(Math.round(Math.random()*8-4))+"vw,"+(Math.round(Math.random()*8-4))+"vh)";
    }
}
function ssStart(c){
    const root=document.getElementById("screensaver");if(!root)return;
    ssActive=true;
    const night=ssIsNight(c);ssNightShown=night;
    root.classList.remove("hidden");
    root.classList.toggle("ss-night",night);
    root.classList.toggle("ss-fit",c.fit==="fit");
    clearInterval(ssSlideTimer);ssSlideTimer=null;
    const photos=(c.mode==="Photos"&&c.hasPhotos&&!night);
    const box=document.getElementById("ssOverlay");
    document.getElementById("ssImgA").classList.remove("is-visible");document.getElementById("ssImgB").classList.remove("is-visible");
    box.classList.toggle("ss-centered",!photos);
    box.style.transform="";
    ssUpdateClock(c);
    if(photos){
        ssLoadPhotos(()=>{
            if(!ssActive)return;
            if(ssPhotos.length){
                box.classList.remove("ss-centered");
                ssShowNext();
                ssSlideTimer=setInterval(ssShowNext,Math.max(5,Number(c.slideSeconds)||15)*1000);
            } else box.classList.add("ss-centered");
        });
    }
}
function ssStop(){
    ssActive=false;ssPreview=false;ssNightShown=null;
    clearInterval(ssSlideTimer);ssSlideTimer=null;
    const root=document.getElementById("screensaver");if(root)root.classList.add("hidden");
    ssLast=Date.now();
}
function ssAlertKeys(){
    const keys=new Set();
    lockDevices().forEach(d=>{if(String((d.states||{}).lock||"").toLowerCase()==="unlocked")keys.add("u"+d.id);});
    dashboardDevices.filter(d=>hasCapName(d,"contactsensor")).forEach(d=>{if(String((d.states||{}).contact||"").toLowerCase()==="open")keys.add("c"+d.id);});
    return keys;
}
function ssCheckAlerts(c){
    if(!dashboardDevices.length)return;
    const current=ssAlertKeys();
    if(ssBaseline===null){ssBaseline=current;return;}
    let fresh=false;
    current.forEach(k=>{if(!ssBaseline.has(k))fresh=true;});
    ssBaseline=current;
    if(fresh&&c.wake&&ssActive){ssStop();showPage("security");}
}
function ssTick(){
    const c=ssCfg();
    if(!c.enabled){if(ssActive)ssStop();return;}
    ssCheckAlerts(c);
    if(!ssActive&&!ssEditing()&&Date.now()-ssLast>=Math.max(1,Number(c.idleMinutes)||5)*60000)ssStart(c);
    else if(ssActive){
        if(ssIsNight(c)!==ssNightShown)ssStart(c);else ssUpdateClock(c);
    }
}
setInterval(ssTick,5000);
document.getElementById("screensaver").addEventListener("pointerdown",ev=>{ev.preventDefault();ev.stopPropagation();const c=ssCfg();if(c.tapWake||!c.wake||ssPreview)ssStop();},true);
(function(){
    const btn=document.getElementById("previewScreensaver");
    if(btn)btn.addEventListener("click",()=>{const c=ssCfg();ssPreview=true;ssStart(Object.assign({},c,{enabled:true}));});
})();
function renderSecurity(force){
    const grid=document.getElementById("securityGrid");if(!grid)return;
    const cfg=securityEditDraft||securityCfg();
    const sensorSig=dashboardDevices.filter(d=>hasCapName(d,"contactsensor")||hasCapName(d,"motionsensor")).map(d=>[d.id,(d.states||{}).contact,(d.states||{}).motion]);
    const sig=JSON.stringify([sensorSig,securityLayoutDraft,(dashboardConfig.featureLayouts||{}).security,cfg,window.lastHsmStatus||"",lockDevices().map(d=>[d.id,(d.states||{}).lock]),(dashboardConfig.security||{}).keypadRules,(dashboardConfig.security||{}).requireCodeToArm,(securityMessage&&Date.now()<securityMessage.until)?securityMessage.text:""]);
    if(!force&&grid.dataset.sig===sig&&grid.children.length)return;
    grid.dataset.sig=sig;
    grid.replaceChildren();
    const cards={};
    if(cfg.showHsm){
        const card=document.createElement("div");card.className="card security-card";
        addText(card,"card-title","Safety Monitor");
        const status=String(window.lastHsmStatus||"");
        const v=addText(card,"card-value",status?prettyStatus(status):"Not available");
        const lower=status.toLowerCase();
        if(lower.startsWith("arming"))v.classList.add("hsm-pending");else if(lower.startsWith("armed"))v.classList.add("hsm-armed");else if(lower.indexOf("disarmed")>=0)v.classList.add("hsm-disarmed");
        addText(card,"card-detail",status?"Safety Monitor":"Safety Monitor is not installed or not reporting");
        cards.hsm=card;
    }
    if(cfg.showLocks){
        const locks=lockDevices();
        const card=document.createElement("div");card.className="card security-card";
        addText(card,"card-title","Locks");
        if(!locks.length)addText(card,"card-detail","No lock devices are authorized for this dashboard.");
        locks.forEach(dev=>{
            const row=document.createElement("div");row.className="security-lock-row";
            const st=String((dev.states||{}).lock||"unknown").toLowerCase();
            const info=document.createElement("div");
            addText(info,"device-name",dev.name);
            const stText=addText(info,"security-lock-state "+(st==="locked"?"is-locked":"is-open"),prettyStatus(st));
            row.appendChild(info);
            const feedback=document.createElement("span");feedback.className="command-feedback";
            const mk=(label,cmd)=>{
                const b=document.createElement("button");b.type="button";b.className="small-button";b.textContent=label;
                b.onclick=()=>{b.disabled=true;feedback.textContent="Sending...";
                    sendSecurityCommand(dev.id,cmd,[]).then(()=>{feedback.textContent="";setTimeout(()=>loadDevices(),900);setTimeout(()=>loadDevices(),2500);})
                      .catch(e=>{feedback.textContent="Error: "+e.message;}).finally(()=>{b.disabled=false;});};
                return b;};
            const btns=document.createElement("div");btns.className="security-lock-buttons";
            if(!securityEditDraft){
                if((dev.commands||[]).some(c=>c.name==="lock"))btns.appendChild(mk("Lock","lock"));
                if(cfg.allowUnlock&&(dev.commands||[]).some(c=>c.name==="unlock"))btns.appendChild(mk("Unlock","unlock"));
            }
            row.appendChild(btns);row.appendChild(feedback);
            card.appendChild(row);
        });
        cards.locks=card;
    }
    if(cfg.keypadEnabled){
        const card=document.createElement("div");card.className="card security-card security-keypad";
        addText(card,"card-title","Keypad");
        const rules=(dashboardConfig.security||{}).keypadRules||{};
        const requireArm=(dashboardConfig.security||{}).requireCodeToArm===true;
        const display=addText(card,"keypad-display","");
        const refresh=()=>{display.textContent=securityCode?"•".repeat(securityCode.length):"Enter code";};refresh();
        const pad=document.createElement("div");pad.className="keypad-pad";
        ["1","2","3","4","5","6","7","8","9","C","0","⌫"].forEach(k=>{
            const b=document.createElement("button");b.type="button";b.className="small-button keypad-key";b.textContent=k;
            b.onclick=()=>{
                if(k==="C")securityCode="";else if(k==="⌫")securityCode=securityCode.slice(0,-1);else if(securityCode.length<12)securityCode+=k;
                refresh();};
            pad.appendChild(b);});
        card.appendChild(pad);
        const liveMsg=(securityMessage&&Date.now()<securityMessage.until)?securityMessage.text:"";
        const msgKind=/^(Error|Enter your code)/.test(liveMsg)?" is-error":(liveMsg.endsWith(" sent.")?" is-ok":"");
        const feedback=addText(card,"keypad-message"+msgKind,liveMsg);
        const row=document.createElement("div");row.className="keypad-commands";
        [["Arm Home","arm_home"],["Arm Away","arm_away"],["Disarm","disarm"],["Panic","panic"]].forEach(def=>{
            const b=document.createElement("button");b.type="button";b.className="small-button keypad-command"+(def[1]==="panic"?" keypad-panic":"");b.textContent=def[1]==="panic"?"PANIC":def[0];
            if(securityEditDraft)b.disabled=true;
            if(rules[def[1]]===false)b.title="No rule assigned in the app settings yet";
            b.onclick=()=>{
                const needs=def[1]==="disarm"||(def[1]!=="panic"&&requireArm);
                if(needs&&!securityCode){setSecurityMessage("Enter your code first.");return;}
                const code=needs?securityCode:"";
                row.querySelectorAll("button").forEach(x=>{x.disabled=true;});setSecurityMessage("Sending...",true);
                fetch(KEYPAD_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({button:def[1],code:code})})
                  .then(r=>r.text().then(t=>{let d={};try{d=t?JSON.parse(t):{};}catch(e){d={};}return {ok:r.ok,d:d,status:r.status};}))
                  .then(res=>{if(!res.ok||!res.d.success)throw new Error(res.d.error||("Keypad request failed ("+res.status+")"));securityCode="";setSecurityMessage(def[0]+" sent.");})
                  .catch(e=>{securityCode="";setSecurityMessage("Error: "+e.message);});
            };
            row.appendChild(b);});
        card.appendChild(row);
        const missing=[["Arm Home","arm_home"],["Arm Away","arm_away"],["Disarm","disarm"],["Panic","panic"]].filter(d=>rules[d[1]]===false).map(d=>d[0]);
        if(missing.length)addText(card,"card-detail","No rule assigned yet for: "+missing.join(", ")+". Choose rules in the Hubitat app settings.");
        cards.keypad=card;
    }
    const sensorCard=(title,list,key,hot,hotLabel,coolLabel)=>{
        const card=document.createElement("div");card.className="card security-card";
        addText(card,"card-title",title);
        const hotCount=list.filter(d=>String((d.states||{})[key]||"").toLowerCase()===hot).length;
        addText(card,"card-value",hotCount+" "+hotLabel);
        if(!list.length)addText(card,"card-detail","No devices found. Select them in the Hubitat app settings.");
        list.slice().sort((x,y)=>String(x.name).localeCompare(String(y.name))).forEach(dev=>{
            const row=document.createElement("div");row.className="security-lock-row";
            const st=String((dev.states||{})[key]||"unknown").toLowerCase();
            const info=document.createElement("div");
            addText(info,"device-name",dev.name);
            addText(info,"security-lock-state "+(st===hot?"is-open":"is-locked"),st===hot?hotLabel:(st==="unknown"?"Unknown":coolLabel));
            row.appendChild(info);card.appendChild(row);
        });
        return card;
    };
    if(cfg.showContacts)cards.contacts=sensorCard("Contact Sensors",dashboardDevices.filter(d=>hasCapName(d,"contactsensor")),"contact","open","open","closed");
    if(cfg.showMotion)cards.motion=sensorCard("Motion Sensors",dashboardDevices.filter(d=>hasCapName(d,"motionsensor")),"motion","active","active","inactive");
    const ids=["hsm","locks","keypad","contacts","motion"].filter(k=>cards[k]);
    const editing=!!securityEditDraft;
    if(editing)securityLayoutDraft=normalizedFeatureLayout(securityLayoutDraft,ids,securitySize);
    const layout=editing?securityLayoutDraft:normalizedFeatureLayout((dashboardConfig.featureLayouts||{}).security,ids,securitySize);
    grid.classList.toggle("home-editing",editing);
    layout.forEach((item,index)=>{
        const card=cards[item.id];if(!card)return;
        const tile=document.createElement("div");tile.className="home-component";tile.dataset.layoutIndex=String(index);tile.dataset.roomDevice=String(item.id);
        tile.style.setProperty("--home-col",String(item.colSpan||1));tile.style.setProperty("--home-row",String(item.rowSpan||1));
        tile.style.setProperty("--home-col-start",String(item.col||1));tile.style.setProperty("--home-row-start",String(item.row||1));
        tile.appendChild(card);
        configureGridEditHandles(tile,item,{editing:editing,rootId:"securityGrid",rerender:()=>renderSecurity(true)});
        grid.appendChild(tile);
    });
    if(!grid.children.length)addText(grid,"empty","Nothing is shown on this page. Long-press the page title to open Security settings.");
    fitFeatureGrid("securityGrid","securityPage");
}
function renderSecurityEditor(){
    const panel=document.getElementById("securityEditPanel");if(!panel||!securityEditDraft)return;
    const d=securityEditDraft;
    const body=document.getElementById("securityEditBody");body.replaceChildren();
    const toggle=(key,label,hint)=>{
        const wrap=document.createElement("label");wrap.className="security-edit-toggle";
        const cb=document.createElement("input");cb.type="checkbox";cb.checked=d[key]===true;
        cb.onchange=()=>{d[key]=cb.checked;renderSecurityEditor();renderSecurity();};
        const t=document.createElement("span");t.textContent=label;wrap.append(cb,t);
        if(hint){addText(wrap,"control-params",hint);}
        body.appendChild(wrap);};
    toggle("showHsm","Show Safety Monitor status");
    toggle("showLocks","Show locks");
    if(d.showLocks)toggle("allowUnlock","Allow unlocking from this dashboard","Off means locks can only be locked here.");
    toggle("showContacts","Show all contact sensors");
    toggle("showMotion","Show all motion sensors");
    toggle("keypadEnabled","Show keypad","The rules each button runs, and the locks that verify codes, are chosen in the Hubitat app settings.");
}
function startSecurityEditMode(){
    if(!dashboardConfig.homeEditEnabled)return;
    securityEditDraft=JSON.parse(JSON.stringify(securityCfg()));
    const saved=(dashboardConfig.featureLayouts||{}).security;
    securityLayoutDraft=Array.isArray(saved)?JSON.parse(JSON.stringify(saved)):[];
    document.getElementById("securityEditPanel").classList.remove("hidden");
    document.getElementById("securityEditToolbar").classList.remove("hidden");
    renderSecurityEditor();renderSecurity(true);
}
function stopSecurityEditMode(){
    securityEditDraft=null;securityLayoutDraft=null;
    const p=document.getElementById("securityEditPanel");if(p)p.classList.add("hidden");
    const t=document.getElementById("securityEditToolbar");if(t)t.classList.add("hidden");
    renderSecurity(true);
}
document.getElementById("securityEditCancel").addEventListener("click",stopSecurityEditMode);
document.getElementById("securityAutoFit").addEventListener("click",()=>{
    if(!securityEditDraft)return;
    resetHomeFit("securityGrid");
    const m=homeGridMetrics("securityGrid");
    Array.from(m.root.children).forEach(node=>{
        const item=securityLayoutDraft[Number(node.dataset.layoutIndex)];
        if(!item||!node.classList.contains("home-component"))return;
        const inner=node.firstElementChild;
        node.style.alignSelf="start";
        if(inner){inner.style.height="auto";inner.style.minHeight="0";}
        const needed=Math.ceil((node.offsetHeight+m.rowGap)/(m.rowBase+m.rowGap));
        node.style.removeProperty("align-self");
        if(inner){inner.style.removeProperty("height");inner.style.removeProperty("min-height");}
        item.rowSpan=Math.max(1,Math.min(12,needed));
    });
    renderSecurity(true);
});
document.getElementById("securityEditSave").addEventListener("click",()=>{
    if(!securityEditDraft)return;
    const layout=(securityLayoutDraft||[]).map(i=>({id:String(i.id),row:Math.max(1,Number(i.row)||1),col:Math.max(1,Number(i.col)||1),colSpan:Math.max(1,Number(i.colSpan)||1),rowSpan:Math.max(1,Number(i.rowSpan)||1)}));
    const btn=document.getElementById("securityEditSave");btn.disabled=true;
    saveDashboardConfig({action:"saveSecurity",settings:securityEditDraft})
      .then(()=>saveDashboardConfig({action:"saveFeatureLayout",feature:"security",layout:layout}))
      .then(()=>stopSecurityEditMode()).catch(e=>alert("Unable to save Security settings: "+e.message)).finally(()=>{btn.disabled=false;});
});
""" +
        """
var favEditDraft=null,favLayoutDraft=null,favRuleOptions=null;
function shortcutsList(){return Array.isArray(dashboardConfig.shortcuts)?dashboardConfig.shortcuts:[];}
function favSizeFor(list){return id=>{const sc=list.find(x=>"fav:"+x.id===id);return sc&&sc.type==="device"?{colSpan:2,rowSpan:3}:{colSpan:2,rowSpan:1};};}
function favDeviceList(){return dashboardDevices.filter(d=>entertainmentRoomFor(d).id!=="__unassigned__").sort((a,b)=>String(a.name).localeCompare(String(b.name)));}
function newShortcutId(){return "s"+Date.now().toString(36)+Math.floor(Math.random()*1000).toString(36);}
function buildFavoriteCard(sc,editing){
    const card=document.createElement("div");card.className="card fav-card";
    const b=document.createElement("button");b.type="button";b.className="fav-button";
    const isMode=sc.type==="mode";
    const active=isMode&&String(window.currentModeName||"")===String(sc.target);
    if(active)b.classList.add("is-active");
    addText(b,"fav-name",sc.name||(isMode?sc.target:"Rule "+sc.target));
    const detail=addText(b,"fav-detail",isMode?(active?"Current mode":"Tap to switch"):"Tap to run");
    if(editing)b.disabled=true;
    b.onclick=()=>{
        b.disabled=true;detail.textContent="Sending...";
        fetch(SHORTCUT_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({id:sc.id})})
          .then(r=>r.text().then(t=>{let d={};try{d=t?JSON.parse(t):{};}catch(e){d={};}return {ok:r.ok,d:d,status:r.status};}))
          .then(res=>{if(!res.ok||!res.d.success)throw new Error(res.d.error||("Request failed ("+res.status+")"));detail.textContent="Done";if(isMode){window.currentModeName=sc.target;setTimeout(loadStatus,800);}})
          .catch(e=>{detail.textContent="Error: "+e.message;})
          .finally(()=>{setTimeout(()=>renderFavorites(true),2500);});
    };
    card.appendChild(b);return card;
}
function renderFavorites(force){
    const grid=document.getElementById("favoritesGrid");if(!grid)return;
    const editing=!!favEditDraft;
    const list=editing?favEditDraft:shortcutsList();
    const devStates=list.filter(x=>x.type==="device").map(x=>{const d=dashboardDevices.find(y=>String(y.id)===String(x.target));return d?[d.id,d.states]:[x.target];});
    const sig=JSON.stringify([list,devStates,favLayoutDraft,(dashboardConfig.featureLayouts||{}).favorites,window.currentModeName||"",editing]);
    if(!force&&grid.dataset.sig===sig&&grid.children.length)return;
    grid.dataset.sig=sig;grid.replaceChildren();
    const ids=list.map(i=>"fav:"+i.id);
    if(editing)favLayoutDraft=normalizedFeatureLayout(favLayoutDraft,ids,favSizeFor(list));
    const layout=editing?favLayoutDraft:normalizedFeatureLayout((dashboardConfig.featureLayouts||{}).favorites,ids,favSizeFor(list));
    grid.classList.toggle("home-editing",editing);
    layout.forEach((item,index)=>{
        const sc=list.find(x=>"fav:"+x.id===item.id);if(!sc)return;
        const tile=document.createElement("div");tile.className="home-component";tile.dataset.layoutIndex=String(index);tile.dataset.roomDevice=String(item.id);
        tile.style.setProperty("--home-col",String(item.colSpan||1));tile.style.setProperty("--home-row",String(item.rowSpan||1));
        tile.style.setProperty("--home-col-start",String(item.col||1));tile.style.setProperty("--home-row-start",String(item.row||1));
        if(sc.type==="device"){
            const dev=dashboardDevices.find(d=>String(d.id)===String(sc.target));
            if(!dev){const miss=document.createElement("div");miss.className="card";addText(miss,"card-detail","This device is no longer available.");tile.appendChild(miss);}
            else tile.appendChild(buildRoomDeviceCardSafe(entertainmentRoomFor(dev),dev));
        } else tile.appendChild(buildFavoriteCard(sc,editing));
        configureGridEditHandles(tile,item,{editing:editing,rootId:"favoritesGrid",rerender:()=>renderFavorites(true)});
        grid.appendChild(tile);
    });
    if(!grid.children.length)addText(grid,"empty",editing?"Add a shortcut using the buttons above.":"No favorites yet. Long-press the page title, enter your PIN, and add mode, rule or device favorites.");
    fitFeatureGrid("favoritesGrid","favoritesPage");
}
function renderFavoritesEditor(){
    const body=document.getElementById("favoritesEditBody");if(!body||!favEditDraft)return;
    body.replaceChildren();
    favEditDraft.forEach((sc,i)=>{
        const row=document.createElement("div");row.className="fav-edit-row";
        if(sc.type!=="device"){
            const name=document.createElement("input");name.type="text";name.className="filter";name.maxLength=40;name.placeholder="Button label";name.value=sc.name||"";
            name.onchange=()=>{sc.name=name.value.trim();renderFavorites(true);};
            row.appendChild(name);
        }
        addText(row,"control-params",sc.type==="mode"?"Set mode":(sc.type==="device"?"Device":"Run rule"));
        if(sc.type==="device"){
            const sel=document.createElement("select");sel.className="filter";
            const none=document.createElement("option");none.value="";none.textContent="Select a device";sel.appendChild(none);
            favDeviceList().forEach(d=>{const o=document.createElement("option");o.value=String(d.id);o.textContent=d.name+" ("+entertainmentRoomFor(d).name+")";sel.appendChild(o);});
            sel.value=String(sc.target||"");
            sel.onchange=()=>{sc.target=sel.value;const d=dashboardDevices.find(x=>String(x.id)===sel.value);sc.name=d?d.name:"";renderFavorites(true);};
            row.appendChild(sel);
        } else if(sc.type==="mode"){
            const sel=document.createElement("select");sel.className="filter";
            (window.hubModes||[]).forEach(m=>{const o=document.createElement("option");o.value=m;o.textContent=m;sel.appendChild(o);});
            sel.value=sc.target||"";
            sel.onchange=()=>{if(!sc.name||sc.name===sc.target)sc.name=sel.value;sc.target=sel.value;renderFavoritesEditor();renderFavorites(true);};
            row.appendChild(sel);
        } else if(favRuleOptions&&favRuleOptions.length){
            const sel=document.createElement("select");sel.className="filter";
            const none=document.createElement("option");none.value="";none.textContent="Select a rule";sel.appendChild(none);
            favRuleOptions.forEach(r=>{const o=document.createElement("option");o.value=String(r.id);o.textContent=r.name;sel.appendChild(o);});
            sel.value=String(sc.target||"");
            sel.onchange=()=>{const r=favRuleOptions.find(x=>String(x.id)===sel.value);if(r&&!sc.name)sc.name=r.name;sc.target=sel.value;renderFavoritesEditor();renderFavorites(true);};
            row.appendChild(sel);
        } else {
            const idIn=document.createElement("input");idIn.type="text";idIn.className="filter";idIn.placeholder="Rule ID (number)";idIn.value=sc.target||"";
            idIn.onchange=()=>{sc.target=idIn.value.trim();renderFavorites(true);};
            row.appendChild(idIn);
        }
        const del=document.createElement("button");del.type="button";del.className="small-button";del.textContent="Remove";
        del.onclick=()=>{favEditDraft.splice(i,1);renderFavoritesEditor();renderFavorites(true);};
        row.appendChild(del);
        body.appendChild(row);
    });
    if(!favEditDraft.length)addText(body,"card-detail","No shortcuts yet.");
}
function startFavoritesEditMode(){
    if(!dashboardConfig.homeEditEnabled)return;
    favEditDraft=JSON.parse(JSON.stringify(shortcutsList()));
    const saved=(dashboardConfig.featureLayouts||{}).favorites;
    favLayoutDraft=Array.isArray(saved)?JSON.parse(JSON.stringify(saved)):[];
    document.getElementById("favoritesEditPanel").classList.remove("hidden");
    document.getElementById("favoritesEditToolbar").classList.remove("hidden");
    renderFavoritesEditor();renderFavorites(true);
    fetch(RULES_URL,{cache:"no-store"}).then(r=>r.json()).then(d=>{favRuleOptions=d.rules||[];if(favEditDraft)renderFavoritesEditor();}).catch(()=>{favRuleOptions=[];});
}
function stopFavoritesEditMode(){
    favEditDraft=null;favLayoutDraft=null;
    const p=document.getElementById("favoritesEditPanel");if(p)p.classList.add("hidden");
    const t=document.getElementById("favoritesEditToolbar");if(t)t.classList.add("hidden");
    renderFavorites(true);
}
document.getElementById("favoritesAddMode").addEventListener("click",()=>{
    if(!favEditDraft)return;
    const first=(window.hubModes||[])[0]||"";
    favEditDraft.push({id:newShortcutId(),type:"mode",name:first,target:first});
    renderFavoritesEditor();renderFavorites(true);
});
document.getElementById("favoritesAddDevice").addEventListener("click",()=>{
    if(!favEditDraft)return;
    favEditDraft.push({id:newShortcutId(),type:"device",name:"",target:""});
    renderFavoritesEditor();renderFavorites(true);
});
document.getElementById("favoritesAddRule").addEventListener("click",()=>{
    if(!favEditDraft)return;
    favEditDraft.push({id:newShortcutId(),type:"rule",name:"",target:""});
    renderFavoritesEditor();renderFavorites(true);
});
document.getElementById("favoritesEditCancel").addEventListener("click",stopFavoritesEditMode);
document.getElementById("favoritesAutoFit").addEventListener("click",()=>{
    if(!favEditDraft)return;
    resetHomeFit("favoritesGrid");
    const m=homeGridMetrics("favoritesGrid");
    Array.from(m.root.children).forEach(node=>{
        const item=favLayoutDraft[Number(node.dataset.layoutIndex)];
        if(!item||!node.classList.contains("home-component"))return;
        const inner=node.firstElementChild;
        node.style.alignSelf="start";
        if(inner){inner.style.height="auto";inner.style.minHeight="0";}
        const needed=Math.ceil((node.offsetHeight+m.rowGap)/(m.rowBase+m.rowGap));
        node.style.removeProperty("align-self");
        if(inner){inner.style.removeProperty("height");inner.style.removeProperty("min-height");}
        item.rowSpan=Math.max(1,Math.min(12,needed));
    });
    renderFavorites(true);
});
document.getElementById("favoritesEditSave").addEventListener("click",()=>{
    if(!favEditDraft)return;
    const shortcuts=favEditDraft.filter(sc=>sc.target).map(sc=>({id:sc.id,type:sc.type,name:sc.name||"",target:String(sc.target)}));
    const keep=new Set(shortcuts.map(sc=>"fav:"+sc.id));
    const layout=(favLayoutDraft||[]).filter(i=>keep.has(String(i.id))).map(i=>({id:String(i.id),row:Math.max(1,Number(i.row)||1),col:Math.max(1,Number(i.col)||1),colSpan:Math.max(1,Number(i.colSpan)||1),rowSpan:Math.max(1,Number(i.rowSpan)||1)}));
    const btn=document.getElementById("favoritesEditSave");btn.disabled=true;
    saveDashboardConfig({action:"saveShortcuts",shortcuts:shortcuts})
      .then(()=>saveDashboardConfig({action:"saveFeatureLayout",feature:"favorites",layout:layout}))
      .then(()=>stopFavoritesEditMode()).catch(e=>alert("Unable to save Favorites: "+e.message)).finally(()=>{btn.disabled=false;});
});
""" +
        """
function loadConfig() {
    fetch(CONFIG_URL,{cache:"no-store"}).then(r=>{if(!r.ok) throw new Error("HTTP "+r.status); return r.json();})
      .then(data=>{dashboardConfig=data.config||{rooms:[],placements:{}}; window.configLoaded=true; applyAdminNav(); renderDashboardRoomList(); renderRoomDashboardNavigation(); renderCalendarSelection(); updateHomeGlance(); renderHomeLayout(); renderLightingDashboard();})
      .catch(e=>{document.getElementById("roomList").textContent="Unable to load dashboard configuration: "+e.message;});
}

const HOME_COMPONENTS = [
    {id:"statusline",label:"Status Bar"},{id:"lighting",label:"Lighting"},{id:"audio",label:"Entertainment"},{id:"climate",label:"Climate"},{id:"security",label:"Security"},
    {id:"weather",label:"Local Weather"},{id:"radar",label:"Weather Radar"},{id:"agenda",label:"Today's Agenda"},{id:"calendar",label:"Family Calendar"},{id:"connection",label:"Hubitat Connection"},
    {id:"rooms",label:"Rooms"},{id:"devices",label:"Devices"},{id:"mode",label:"Current Mode"},{id:"hsm",label:"Safety Monitor"},{id:"quickControls",label:"Quick Controls"}
];
function homeDefaultSpan(id){return (id==="calendar"||id==="statusline")?6:(id==="radar"?3:(id==="agenda"?2:1));}
function homeDefaultRows(id){return id==="agenda"?3:1;}
function defaultHomeLayout(){let row=1,col=1;const list=HOME_COMPONENTS.filter(c=>c.id!=="agenda").map(c=>{const span=homeDefaultSpan(c.id);if(col+span-1>6){row++;col=1;}const item={type:"component",id:c.id,visible:!(c.id==="connection"||c.id==="devices"||c.id==="calendar"),row:row,col:col,colSpan:span,rowSpan:homeDefaultRows(c.id)};col+=span;if(col>6){row++;col=1;}return item;});const bottom=list.reduce((m,i)=>Math.max(m,i.row+i.rowSpan),1);list.push({type:"component",id:"agenda",visible:true,row:bottom,col:1,colSpan:2,rowSpan:3});return list;}
function normalizedHomeLayout(){
    const saved=Array.isArray(dashboardConfig.homeLayout)?dashboardConfig.homeLayout:[];
    if(!saved.length)return defaultHomeLayout();
    const seen=new Set(),out=[];let nextRow=1,nextCol=1;
    const place=(item)=>{let row=Math.max(1,Math.min(100,Number(item.row)||nextRow));let span=Math.max(1,Math.min(6,Number(item.colSpan)||homeDefaultSpan(item.id)));let col=Math.max(1,Math.min(7-span,Number(item.col)||nextCol));if(!item.col&&col+span-1>6){row++;col=1;}nextRow=Math.max(nextRow,row);nextCol=col+span;if(nextCol>6){nextRow++;nextCol=1;}return {row,col,colSpan:span,rowSpan:Math.max(1,Math.min(12,Number(item.rowSpan)||homeDefaultRows(item.id)))};};
    saved.forEach(item=>{if(!item||typeof item!=="object")return;
      if(item.type==="component"&&HOME_COMPONENTS.some(c=>c.id===item.id)&&!seen.has(item.id)){seen.add(item.id);out.push({type:"component",id:item.id,visible:item.visible!==false,...place(item)});}
      else if(item.type==="group"&&Array.isArray(item.components)){const members=item.components.filter(id=>HOME_COMPONENTS.some(c=>c.id===id)&&!seen.has(id));if(members.length){members.forEach(id=>seen.add(id));out.push({type:"group",id:String(item.id||("group_"+out.length)),name:String(item.name||"Home Group").slice(0,50),...place(item),components:members.map(id=>({id:id,visible:!(item.visibility&&item.visibility[id]===false)}))});}}
    });
    HOME_COMPONENTS.forEach(c=>{if(!seen.has(c.id)){const item={type:"component",id:c.id,visible:c.id!=="calendar"||!out.some(o=>o.id==="agenda"),colSpan:homeDefaultSpan(c.id),rowSpan:homeDefaultRows(c.id)};if(c.id==="agenda"){const bottom=out.reduce((m,o)=>Math.max(m,(o.row||1)+(o.rowSpan||1)),1);item.row=bottom;item.col=1;}out.push({type:"component",id:c.id,visible:item.visible,...place(item)});}});return out;
}
function renderHomeLayout(){
    const root=document.getElementById("homeLayoutContainer");if(!root)return;
    const nodes={};root.querySelectorAll(".home-component[data-home-id]").forEach(node=>{nodes[node.dataset.homeId]=node;});
    const layout=homeVisualDraft || normalizedHomeLayout();root.replaceChildren();
    layout.forEach((item,index)=>{
        if(item.type==="component"){
            const node=nodes[item.id];if(!node)return;node.style.display=item.visible?"":"none";
            node.style.setProperty("--home-col",String(item.colSpan||3));node.style.setProperty("--home-row",String(item.rowSpan||1));node.style.setProperty("--home-col-start",String(item.col||1));node.style.setProperty("--home-row-start",String(item.row||1));
            node.dataset.layoutIndex=String(index);
            configureHomeVisualItem(node,item,index);
            root.appendChild(node);
        }else if(item.type==="group"){
            const group=document.createElement("div");group.className="home-layout-group";group.style.setProperty("--home-col",String(item.colSpan||6));group.style.setProperty("--home-row",String(item.rowSpan||1));group.style.setProperty("--home-col-start",String(item.col||1));group.style.setProperty("--home-row-start",String(item.row||1));
            const visible=item.components.filter(c=>c.visible!==false);if(!visible.length)group.style.display="none";
            const heading=document.createElement("div");heading.className="home-layout-group-title";heading.textContent=item.name;group.appendChild(heading);
            const inner=document.createElement("div");inner.className="home-layout-group-grid";
            item.components.forEach(member=>{const node=nodes[member.id];if(!node)return;node.style.display=member.visible===false?"none":"";node.style.removeProperty("--home-col");node.style.removeProperty("--home-row");node.style.removeProperty("--home-col-start");node.style.removeProperty("--home-row-start");inner.appendChild(node);});
            group.dataset.layoutIndex=String(index);
            group.appendChild(inner);
            configureHomeVisualItem(group,item,index);
            root.appendChild(group);
        }
    });
    root.classList.toggle("home-editing",!!homeVisualDraft);
    fitHomeTiles();
    if(weatherRadarLocation) initializeWeatherRadar(weatherRadarLocation.latitude,weatherRadarLocation.longitude);
}
let homeFitting=false,homeFitTimer=null;
function homeFitWrap(host){
    let wrap=host.querySelector(":scope > .fit-wrap");
    if(!wrap){
        wrap=document.createElement("div");wrap.className="fit-wrap";
        Array.from(host.childNodes).forEach(n=>{
            if(n.nodeType===1&&n.classList&&(n.classList.contains("home-edit-move")||n.classList.contains("home-edit-resize")))return;
            wrap.appendChild(n);
        });
        host.insertBefore(wrap,host.firstChild);
    }
    return wrap;
}
function fitHomeHost(host,opts){
    const wrap=homeFitWrap(host);
    const cs=getComputedStyle(host);
    const availW=host.clientWidth-(parseFloat(cs.paddingLeft)||0)-(parseFloat(cs.paddingRight)||0);
    const availH=host.clientHeight-(parseFloat(cs.paddingTop)||0)-(parseFloat(cs.paddingBottom)||0);
    if(availW<=0||availH<=0)return;
    const minW=(opts&&opts.minW)||0,cap=(opts&&opts.hi)||1.5;
    const fits=s=>{wrap.style.width=(availW/s)+"px";return availW/s>=minW&&wrap.offsetHeight*s<=availH;};
    let lo=0.3,top=cap,best=lo;
    if(fits(top))best=top;
    else{for(let i=0;i<9;i++){const mid=(lo+top)/2;if(fits(mid)){best=mid;lo=mid;}else top=mid;}}
    if(Math.abs(best-1)<0.02){wrap.style.width="";wrap.style.transform="";return;}
    wrap.style.width=(availW/best)+"px";
    wrap.style.transformOrigin="0 0";
    wrap.style.transform="scale("+best+")";
}
function resetHomeFit(rootId){
    const root=document.getElementById(rootId||"homeLayoutContainer");if(!root)return;
    root.querySelectorAll(".fit-wrap").forEach(w=>{w.style.width="";w.style.transform="";});
}
function fitHomeTiles(){
    const root=document.getElementById("homeLayoutContainer"),page=document.getElementById("homePage");
    if(!root||!page||page.classList.contains("hidden"))return;
    homeFitting=true;
    try{
        root.querySelectorAll(".home-layout-group-grid > .home-component").forEach(n=>{const w=n.firstElementChild&&n.firstElementChild.querySelector(":scope > .fit-wrap");if(w){w.style.width="";w.style.transform="";}});
        Array.from(root.children).forEach(node=>{
            if(node.style.display==="none")return;
            if(node.classList.contains("home-layout-group")){fitHomeHost(node);return;}
            if(node.dataset.homeId==="radar"||node.dataset.homeId==="statusline"||node.dataset.homeId==="agenda")return;
            if(node.firstElementChild)fitHomeHost(node.firstElementChild);
        });
    }finally{
        if(homeFitObserver)homeFitObserver.takeRecords();
        homeFitting=false;
    }
}
const ROOM_FIT={minW:260,hi:3};
function fitNodeLive(node){
    homeFitting=true;
    try{
        if(node.dataset.noFit)return;
        if(node.dataset.roomDevice){if(node.firstElementChild)fitHomeHost(node.firstElementChild,ROOM_FIT);}
        else if(node.classList.contains("home-layout-group"))fitHomeHost(node);
        else if(node.dataset.homeId!=="radar"&&node.dataset.homeId!=="agenda"&&node.firstElementChild)fitHomeHost(node.firstElementChild);
    }finally{
        if(homeFitObserver)homeFitObserver.takeRecords();
        homeFitting=false;
    }
}
function fitRoomTiles(){
    const root=document.getElementById("roomDashboardContent"),page=document.getElementById("roomDashboardPage");
    if(!root||!page||page.classList.contains("hidden"))return;
    homeFitting=true;
    try{
        Array.from(root.children).forEach(node=>{if(node.classList.contains("home-component")&&node.firstElementChild)fitHomeHost(node.firstElementChild,ROOM_FIT);});
    }finally{
        if(homeFitObserver)homeFitObserver.takeRecords();
        homeFitting=false;
    }
}
function fitEntertainmentTiles(){
    const root=document.getElementById("entertainmentGrid"),page=document.getElementById("entertainmentPage");
    if(!root||!page||page.classList.contains("hidden"))return;
    homeFitting=true;
    try{
        Array.from(root.children).forEach(node=>{
            if(!node.classList.contains("home-component")||node.dataset.noFit)return;
            if(node.firstElementChild)fitHomeHost(node.firstElementChild,ROOM_FIT);
        });
    }finally{
        if(homeFitObserver)homeFitObserver.takeRecords();
        homeFitting=false;
    }
}
function fitAllTiles(){fitHomeTiles();fitRoomTiles();fitEntertainmentTiles();fitFeatureGrid("climateGrid","climatePage");fitFeatureGrid("securityGrid","securityPage");fitFeatureGrid("favoritesGrid","favoritesPage");}
function scheduleHomeFit(){clearTimeout(homeFitTimer);homeFitTimer=setTimeout(fitAllTiles,80);}
const homeFitObserver=new MutationObserver(records=>{
    if(homeFitting)return;
    const relevant=records.some(r=>{const el=r.target.nodeType===1?r.target:r.target.parentElement;return !(el&&el.closest&&el.closest('[data-home-id="radar"]'));});
    if(relevant)scheduleHomeFit();
});
homeFitObserver.observe(document.getElementById("homeLayoutContainer"),{childList:true,subtree:true,characterData:true});
homeFitObserver.observe(document.getElementById("roomDashboardContent"),{childList:true,subtree:true,characterData:true});
homeFitObserver.observe(document.getElementById("entertainmentGrid"),{childList:true,subtree:true,characterData:true});
homeFitObserver.observe(document.getElementById("climateGrid"),{childList:true,subtree:true,characterData:true});
homeFitObserver.observe(document.getElementById("securityGrid"),{childList:true,subtree:true,characterData:true});
homeFitObserver.observe(document.getElementById("favoritesGrid"),{childList:true,subtree:true,characterData:true});
window.addEventListener("resize",scheduleHomeFit);
function dashboardEditingAvailable(){
    const home=document.getElementById("homePage"),room=document.getElementById("roomDashboardPage");
    const ent=document.getElementById("entertainmentPage");
    return !!((home&&!home.classList.contains("hidden"))||(ent&&!ent.classList.contains("hidden"))||pageVisible("climatePage")||pageVisible("securityPage")||pageVisible("favoritesPage")||(room&&!room.classList.contains("hidden")&&currentRoomObject()));
}
function currentRoomObject(){return (dashboardConfig.rooms||[]).find(r=>String(r.id)===String(activeRoomDashboardId));}
function startActiveDashboardEditMode(){
    const home=document.getElementById("homePage");
    const ent=document.getElementById("entertainmentPage");
    if(home&&!home.classList.contains("hidden"))startHomeVisualEditMode();
    else if(ent&&!ent.classList.contains("hidden"))startEntertainmentEditMode();
    else if(pageVisible("climatePage"))startClimateEditMode();
    else if(pageVisible("securityPage"))startSecurityEditMode();
    else if(pageVisible("favoritesPage"))startFavoritesEditMode();
    else startRoomVisualEditMode();
}
function normalizedRoomLayout(room){
    const clampNum=(lo,hi,v)=>Math.max(lo,Math.min(hi,v));
    const ids=((dashboardConfig.placements||{})[room.id]||[]).map(String).filter(id=>dashboardDevices.some(d=>String(d.id)===id));
    const saved=((dashboardConfig.roomLayouts||{})[room.id]||[]);
    const byId=new Map(saved.map(i=>[String(i.id),i]));
    const out=[];let bottom=1;
    ids.forEach(id=>{
        const s=byId.get(id);if(!s)return;
        const colSpan=clampNum(1,6,Number(s.colSpan)||2),rowSpan=clampNum(1,12,Number(s.rowSpan)||2);
        const col=clampNum(1,7-colSpan,Number(s.col)||1),row=clampNum(1,200,Number(s.row)||1);
        out.push({id:id,row:row,col:col,colSpan:colSpan,rowSpan:rowSpan});bottom=Math.max(bottom,row+rowSpan);
    });
    let n=0;
    ids.forEach(id=>{if(byId.has(id))return;out.push({id:id,col:1+(n%3)*2,row:bottom+Math.floor(n/3)*2,colSpan:2,rowSpan:2});n++;});
    return out;
}
function startRoomVisualEditMode(){
    if(!dashboardConfig.homeEditEnabled)return;
    const room=currentRoomObject();if(!room)return;
    roomVisualRoomId=String(room.id);
    roomVisualDraft=normalizedRoomLayout(room).map(item=>JSON.parse(JSON.stringify(item)));
    document.getElementById("roomVisualEditToolbar").classList.remove("hidden");
    renderRoomDashboard(room,true);
}
function stopRoomVisualEditMode(){
    const room=currentRoomObject();
    roomVisualDraft=null;roomVisualRoomId=null;
    document.getElementById("roomVisualEditToolbar").classList.add("hidden");
    if(room)renderRoomDashboard(room,true);
}
document.getElementById("roomVisualEditCancel").addEventListener("click",stopRoomVisualEditMode);
document.getElementById("roomVisualEditSave").addEventListener("click",()=>{
    if(!roomVisualDraft)return;
    const button=document.getElementById("roomVisualEditSave");button.disabled=true;
    const payload=roomVisualDraft.map(i=>({id:String(i.id),row:Math.max(1,Number(i.row)||1),col:Math.max(1,Number(i.col)||1),colSpan:Math.max(1,Number(i.colSpan)||2),rowSpan:Math.max(1,Number(i.rowSpan)||2)}));
    saveDashboardConfig({action:"saveRoomLayout",roomId:roomVisualRoomId,roomLayout:payload})
      .then(()=>stopRoomVisualEditMode()).catch(e=>alert("Unable to save dashboard layout: "+e.message)).finally(()=>button.disabled=false);
});
document.getElementById("roomVisualAutoFit").addEventListener("click",()=>{
    if(!roomVisualDraft)return;
    resetHomeFit("roomDashboardContent");
    const m=homeGridMetrics("roomDashboardContent");
    Array.from(m.root.children).forEach(node=>{
        const item=roomVisualDraft[Number(node.dataset.layoutIndex)];
        if(!item||!node.classList.contains("home-component"))return;
        const inner=node.firstElementChild;
        node.style.alignSelf="start";
        if(inner){inner.style.height="auto";inner.style.minHeight="0";}
        const needed=Math.ceil((node.offsetHeight+m.rowGap)/(m.rowBase+m.rowGap));
        node.style.removeProperty("align-self");
        if(inner){inner.style.removeProperty("height");inner.style.removeProperty("min-height");}
        item.rowSpan=Math.max(1,Math.min(12,needed));
    });
    const room=currentRoomObject();if(room)renderRoomDashboard(room,true);
});
function homeGridMetrics(rootId){
    const root=document.getElementById(rootId||"homeLayoutContainer");
    const style=getComputedStyle(root);
    const gap=parseFloat(style.columnGap)||15;
    const rowGap=parseFloat(style.rowGap)||15;
    const colTracks=style.gridTemplateColumns.split(" ").map(parseFloat).filter(Number.isFinite);
    const cols=colTracks.length||6;
    const cell=colTracks.length?colTracks[0]:(root.clientWidth-gap*(cols-1))/cols;
    const rowBase=parseFloat(style.getPropertyValue("--home-row-h"))||110;
    const rowTracks=style.gridTemplateRows.split(" ").map(parseFloat).filter(Number.isFinite);
    return {root,gap,rowGap,cols,cell,rowBase,rowTracks};
}
function configureGridEditHandles(node,item,ctx){
    if(!ctx.editing){
        node.querySelectorAll(".home-edit-move,.home-edit-resize").forEach(handle=>handle.remove());
        return;
    }
    node.querySelectorAll(".home-edit-move,.home-edit-resize").forEach(handle=>handle.remove());
    const moveGrip=document.createElement("button");moveGrip.type="button";moveGrip.className="home-edit-move";moveGrip.title="Drag to place tile on the grid";
    {const mv=document.createElementNS("http://www.w3.org/2000/svg","svg");["viewBox:0 0 24 24","width:16","height:16","fill:none","stroke:currentColor","stroke-width:2.2","stroke-linecap:round","stroke-linejoin:round"].forEach(a=>{const i=a.indexOf(":");mv.setAttribute(a.slice(0,i),a.slice(i+1));});
    ["M12 3v18","M3 12h18","M9 6l3-3 3 3","M9 18l3 3 3-3","M6 9l-3 3 3 3","M18 9l3 3-3 3"].forEach(d=>{const pa=document.createElementNS("http://www.w3.org/2000/svg","path");pa.setAttribute("d",d);mv.appendChild(pa);});
    moveGrip.appendChild(mv);}
    moveGrip.addEventListener("pointerdown",event=>{
        event.preventDefault();event.stopPropagation();
        const m=homeGridMetrics(ctx.rootId);
        const rowStarts=[];let y=0;
        m.rowTracks.forEach(h=>{rowStarts.push(y);y+=h+m.rowGap;});
        node.classList.add("home-edit-dragging");
        const move=ev=>{
            const rect=m.root.getBoundingClientRect();
            const col=Math.max(1,Math.min(m.cols,Math.floor((ev.clientX-rect.left)/(m.cell+m.gap))+1));
            const localY=Math.max(0,ev.clientY-rect.top);
            let row=1;
            for(let i=0;i<rowStarts.length;i++){if(localY>=rowStarts[i])row=i+1;else break;}
            if(localY>y)row=m.rowTracks.length+Math.floor((localY-y)/(m.rowBase+m.rowGap))+1;
            item.col=Math.max(1,Math.min(m.cols-(Number(item.colSpan)||1)+1,col));
            item.row=Math.max(1,row);
            node.style.setProperty("--home-col-start",String(item.col));
            node.style.setProperty("--home-row-start",String(item.row));
        };
        const end=()=>{node.classList.remove("home-edit-dragging");document.removeEventListener("pointermove",move);document.removeEventListener("pointerup",end);ctx.rerender();};
        document.addEventListener("pointermove",move);document.addEventListener("pointerup",end,{once:true});
    });
    node.appendChild(moveGrip);
    const grip=document.createElement("button");grip.type="button";grip.className="home-edit-resize";grip.textContent="↘";grip.title="Drag to resize width and height";
    grip.addEventListener("pointerdown",event=>{
        event.preventDefault();event.stopPropagation();
        const startX=event.clientX,startY=event.clientY,startW=Number(item.colSpan)||1,startH=Number(item.rowSpan)||1;
        const m=homeGridMetrics(ctx.rootId);
        const colStep=m.cell+m.gap,rowStep=m.rowBase+m.rowGap;
        const move=ev=>{
            item.colSpan=Math.max(1,Math.min(m.cols,startW+Math.round((ev.clientX-startX)/colStep)));
            item.rowSpan=Math.max(1,Math.min(12,startH+Math.round((ev.clientY-startY)/rowStep)));
            item.col=Math.min(Number(item.col)||1,Math.max(1,m.cols-item.colSpan+1));
            node.style.setProperty("--home-col",String(item.colSpan));
            node.style.setProperty("--home-row",String(item.rowSpan));
            node.style.setProperty("--home-col-start",String(item.col));
            fitNodeLive(node);
        };
        const end=()=>{document.removeEventListener("pointermove",move);document.removeEventListener("pointerup",end);ctx.rerender();};
        document.addEventListener("pointermove",move);document.addEventListener("pointerup",end,{once:true});
    });
    node.appendChild(grip);
}
function configureHomeVisualItem(node,item,index){configureGridEditHandles(node,item,{editing:!!homeVisualDraft,rootId:"homeLayoutContainer",rerender:renderHomeLayout});}
function startHomeVisualEditMode(){
    if(!dashboardConfig.homeEditEnabled)return;
    homeVisualDraft=normalizedHomeLayout().map(item=>JSON.parse(JSON.stringify(item)));
    document.getElementById("homeVisualEditToolbar").classList.remove("hidden");
    renderHomeLayout();
}
function stopHomeVisualEditMode(){
    homeVisualDraft=null;document.getElementById("homeVisualEditToolbar").classList.add("hidden");renderHomeLayout();
}
function homeLayoutPayload(items){
    return items.map(item=>item.type==="group"?{type:"group",id:item.id,name:item.name,row:Math.max(1,Number(item.row)||1),col:Math.max(1,Number(item.col)||1),colSpan:Math.max(1,Number(item.colSpan)||3),rowSpan:Math.max(1,Number(item.rowSpan)||1),components:item.components.map(c=>c.id),visibility:item.components.reduce((o,c)=>{o[c.id]=c.visible!==false;return o;},{})}:{type:"component",id:item.id,visible:item.visible!==false,row:Math.max(1,Number(item.row)||1),col:Math.max(1,Number(item.col)||1),colSpan:Math.max(1,Number(item.colSpan)||homeDefaultSpan(item.id)),rowSpan:Math.max(1,Number(item.rowSpan)||1)});
}
document.getElementById("homeVisualAutoFit").addEventListener("click",()=>{
    if(!homeVisualDraft)return;
    resetHomeFit();
    const m=homeGridMetrics();
    Array.from(m.root.children).forEach(node=>{
        const item=homeVisualDraft[Number(node.dataset.layoutIndex)];
        if(!item||node.style.display==="none")return;
        const inner=node.classList.contains("home-component")?node.firstElementChild:null;
        node.style.alignSelf="start";
        if(inner){inner.style.height="auto";inner.style.minHeight="0";}
        const needed=Math.ceil((node.offsetHeight+m.rowGap)/(m.rowBase+m.rowGap));
        node.style.removeProperty("align-self");
        if(inner){inner.style.removeProperty("height");inner.style.removeProperty("min-height");}
        item.rowSpan=Math.max(1,Math.min(12,needed));
    });
    renderHomeLayout();
});
document.getElementById("homeVisualManageGroups").addEventListener("click",openHomeLayoutEditor);
document.getElementById("homeVisualEditCancel").addEventListener("click",stopHomeVisualEditMode);
document.getElementById("homeVisualEditSave").addEventListener("click",()=>{
    if(!homeVisualDraft)return;const button=document.getElementById("homeVisualEditSave");button.disabled=true;
    saveDashboardConfig({action:"saveHomeLayout",homeLayout:homeLayoutPayload(homeVisualDraft),homeLayoutLineCount:Math.max(2,...homeVisualDraft.map(x=>Number(x.row)||1))})
      .then(()=>stopHomeVisualEditMode()).catch(e=>alert("Unable to save Home layout: "+e.message)).finally(()=>button.disabled=false);
});

function openHomeLayoutEditor(){
    homeLayoutDraft=(homeVisualDraft||normalizedHomeLayout()).map(item=>JSON.parse(JSON.stringify(item)));
    homeLayoutLineCountDraft=Math.max(1,Number(dashboardConfig.homeLayoutLineCount)||2,...homeLayoutDraft.map(item=>Number(item.row)||1));
    renderHomeLayoutEditor();document.getElementById("homeLayoutEditor").classList.remove("hidden");
}
function closeHomeLayoutEditor(){document.getElementById("homeLayoutEditor").classList.add("hidden");}
function homeLayoutMembers(item){return item.type==="group"?item.components:item.type==="component"?[{id:item.id,visible:item.visible!==false}]:[];}
function renderHomeLayoutEditor(){
    const list=document.getElementById("homeLayoutEditorList");if(!list)return;list.replaceChildren();
    homeLayoutDraft.forEach((item,index)=>{
        const row=document.createElement("div");row.className="home-layout-editor-row";row.draggable=true;row.dataset.index=String(index);
        row.addEventListener("dragstart",e=>{e.dataTransfer.setData("text/plain",String(index));e.dataTransfer.effectAllowed="move";row.classList.add("dragging");});
        row.addEventListener("dragend",()=>row.classList.remove("dragging"));
        row.addEventListener("dragover",e=>{e.preventDefault();row.classList.add("drag-over");});
        row.addEventListener("dragleave",()=>row.classList.remove("drag-over"));
        row.addEventListener("drop",e=>{e.preventDefault();row.classList.remove("drag-over");const from=Number(e.dataTransfer.getData("text/plain"));const to=index;if(!Number.isInteger(from)||from===to||!homeLayoutDraft[from])return;const moved=homeLayoutDraft.splice(from,1)[0];homeLayoutDraft.splice(to,0,moved);renderHomeLayoutEditor();});
        const top=document.createElement("div");top.className="home-layout-preview";
        const left=document.createElement("div");left.style.cssText="display:flex;align-items:center;gap:10px;min-width:0;flex:1;";
        const drag=document.createElement("span");drag.textContent="⠿";drag.style.cssText="font-size:22px;color:#8FA6C8;cursor:grab;";left.appendChild(drag);
        const select=document.createElement("input");select.type="checkbox";select.className="home-layout-select";select.dataset.index=String(index);left.appendChild(select);
        const title=document.createElement("strong");title.textContent=item.type==="group"?item.name:(HOME_COMPONENTS.find(c=>c.id===item.id)?.label||item.id);left.appendChild(title);top.appendChild(left);
        const size=document.createElement("div");size.style.cssText="display:flex;gap:6px;align-items:center;flex-wrap:wrap;";
        if(item.type==="component"){
            const vis=document.createElement("input");vis.type="checkbox";vis.checked=item.visible!==false;vis.title="Show this card";vis.addEventListener("change",()=>item.visible=vis.checked);size.appendChild(vis);
        }else{
            const rename=document.createElement("button");rename.className="small-button";rename.textContent="Rename";rename.onclick=()=>{const value=prompt("Group name:",item.name);if(value&&value.trim()){item.name=value.trim().slice(0,50);renderHomeLayoutEditor();}};size.appendChild(rename);
            const members=document.createElement("div");members.style.cssText="display:flex;gap:10px;flex-wrap:wrap;width:100%;margin:8px 0 0 38px;";
            item.components.forEach(member=>{const label=document.createElement("label");label.style.cssText="display:flex;align-items:center;gap:5px;font-size:12px;color:#D8E2F2;";const check=document.createElement("input");check.type="checkbox";check.checked=member.visible!==false;check.title="Show member card";check.addEventListener("change",()=>member.visible=check.checked);label.append(check,document.createTextNode(HOME_COMPONENTS.find(x=>x.id===member.id)?.label||member.id));const memberIndex=item.components.indexOf(member);const up=document.createElement("button");up.type="button";up.className="small-button";up.textContent="↑";up.title="Move card earlier within group";up.disabled=memberIndex===0;up.style.padding="3px 6px";up.addEventListener("click",()=>{if(memberIndex>0){[item.components[memberIndex-1],item.components[memberIndex]]=[item.components[memberIndex],item.components[memberIndex-1]];renderHomeLayoutEditor();}});label.appendChild(up);const down=document.createElement("button");down.type="button";down.className="small-button";down.textContent="↓";down.title="Move card later within group";down.disabled=memberIndex===item.components.length-1;down.style.padding="3px 6px";down.addEventListener("click",()=>{if(memberIndex<item.components.length-1){[item.components[memberIndex+1],item.components[memberIndex]]=[item.components[memberIndex],item.components[memberIndex+1]];renderHomeLayoutEditor();}});label.appendChild(down);const remove=document.createElement("button");remove.type="button";remove.className="small-button";remove.textContent="Remove";remove.style.padding="3px 6px";remove.addEventListener("click",()=>{item.components=item.components.filter(c=>c.id!==member.id);if(item.components.length<2){const remaining=item.components[0];homeLayoutDraft.splice(index,1,...(remaining?[{type:"component",id:remaining.id,visible:remaining.visible!==false,row:item.row,col:item.col,colSpan:1,rowSpan:1}]:[]));}renderHomeLayoutEditor();});label.appendChild(remove);members.appendChild(label);});const add=document.createElement("button");add.type="button";add.className="small-button";add.textContent="+ Add card";add.addEventListener("click",()=>{const used=new Set(homeLayoutDraft.flatMap(x=>homeLayoutMembers(x).map(m=>m.id)));const available=HOME_COMPONENTS.filter(c=>!used.has(c.id));if(!available.length){alert("All Home cards are already assigned.");return;}const choice=prompt("Add which card?\\n"+available.map((c,i)=>(i+1)+". "+c.label).join("\\n"));const n=Number(choice)-1;if(Number.isInteger(n)&&available[n]){item.components.push({id:available[n].id,visible:true});renderHomeLayoutEditor();}});members.appendChild(add);row.appendChild(members);
        }
        top.appendChild(size);row.appendChild(top);
        const hint=document.createElement("div");hint.className="home-layout-muted";hint.textContent="Drag to change the order (used on phones). Move and resize tiles by dragging on the Home page.";row.appendChild(hint);list.appendChild(row);
    });
}
function selectedHomeLayoutIndexes(){return Array.from(document.querySelectorAll(".home-layout-select:checked")).map(el=>Number(el.dataset.index)).sort((a,b)=>a-b);}
document.getElementById("openHomeLayoutEditor")?.addEventListener("click",openHomeLayoutEditor);
document.getElementById("homeLayoutCancel").addEventListener("click",closeHomeLayoutEditor);
document.getElementById("homeLayoutEditor").addEventListener("click",e=>{if(e.target.id==="homeLayoutEditor")closeHomeLayoutEditor();});
document.getElementById("homeGroupSelected").addEventListener("click",()=>{
    const indexes=selectedHomeLayoutIndexes();if(indexes.length<2){alert("Select at least two cards or groups to combine.");return;}
    const name=prompt("Name this group:","Home Status");if(!name||!name.trim())return;
    const selected=indexes.map(i=>homeLayoutDraft[i]);const components=[];
    selected.forEach(item=>homeLayoutMembers(item).forEach(member=>{if(!components.some(c=>c.id===member.id))components.push({id:member.id,visible:member.visible!==false});}));
    const first=indexes[0];
    const groupW=Math.max(2,Math.min(6,selected.reduce((sum,item)=>sum+(Number(item.colSpan)||1),0)));
    const groupH=Math.max(1,...selected.map(item=>Number(item.rowSpan)||1));
    const groupCol=Math.max(1,Math.min(7-groupW,Number(selected[0].col)||1));
    homeLayoutDraft=homeLayoutDraft.filter((item,i)=>!indexes.includes(i));
    homeLayoutDraft.splice(first,0,{type:"group",id:"group_"+Date.now(),name:name.trim().slice(0,50),row:Math.max(1,Number(selected[0].row)||1),col:groupCol,colSpan:groupW,rowSpan:groupH,components:components});
    renderHomeLayoutEditor();
});
document.getElementById("homeUngroupSelected").addEventListener("click",()=>{
    const indexes=selectedHomeLayoutIndexes();if(!indexes.length){alert("Select a group to ungroup.");return;}
    const kept=[],released=[];
    homeLayoutDraft.forEach((item,i)=>{if(indexes.includes(i)&&item.type==="group")item.components.forEach(c=>released.push({type:"component",id:c.id,visible:c.visible!==false,colSpan:2,rowSpan:2}));else kept.push(item);});
    if(!released.length){alert("Select a group to ungroup.");return;}
    const nextRow=Math.max(1,...kept.map(x=>(Number(x.row)||1)+(Number(x.rowSpan)||1)));
    released.forEach((item,n)=>{item.col=1+(n%3)*2;item.row=nextRow+Math.floor(n/3)*2;});
    homeLayoutDraft=kept.concat(released);renderHomeLayoutEditor();
});
document.getElementById("homeLayoutSave").addEventListener("click",()=>{
    if(homeVisualDraft){homeVisualDraft=homeLayoutDraft.map(item=>JSON.parse(JSON.stringify(item)));closeHomeLayoutEditor();renderHomeLayout();return;}
    const payload=homeLayoutDraft.map(item=>item.type==="group"?{type:"group",id:item.id,name:item.name,row:Math.max(1,Number(item.row)||1),col:Math.max(1,Number(item.col)||1),colSpan:Math.max(1,Number(item.colSpan)||3),rowSpan:Math.max(1,Number(item.rowSpan)||1),components:item.components.map(c=>c.id),visibility:item.components.reduce((o,c)=>{o[c.id]=c.visible!==false;return o;},{})}:{type:"component",id:item.id,visible:item.visible!==false,row:Math.max(1,Number(item.row)||1),col:Math.max(1,Number(item.col)||1),colSpan:Math.max(1,Number(item.colSpan)||homeDefaultSpan(item.id)),rowSpan:Math.max(1,Number(item.rowSpan)||1)});
    const button=document.getElementById("homeLayoutSave");button.disabled=true;
    saveDashboardConfig({action:"saveHomeLayout",homeLayout:payload,homeLayoutLineCount:homeLayoutLineCountDraft}).then(()=>{closeHomeLayoutEditor();renderHomeLayout();}).catch(e=>alert("Unable to save Home page layout: "+e.message)).finally(()=>button.disabled=false);
});

function renderDashboardRoomList() {
    const list=document.getElementById("roomList"); if(!list) return; list.replaceChildren();
    const rooms=(dashboardConfig.rooms||[]).slice().sort((a,b)=>(a.order||0)-(b.order||0));
    if(!rooms.length){list.textContent="No dashboard rooms found.";return;}
    const buildRoomAdminCard=(room,index,emptyMode)=>{
        const card=document.createElement("div"); card.className="room-admin";
        const head=document.createElement("div"); head.className="room-admin-head";
        const title=document.createElement("div"); title.className="room-admin-title"; title.textContent=room.name+(room.source==="hubitat"?" · Hubitat room":" · Dashboard room")+" · "+roomDeviceCount(room)+(roomDeviceCount(room)===1?" device":" devices"); head.appendChild(title);
        const actions=document.createElement("div"); actions.className="room-actions";
        const rename=document.createElement("button"); rename.className="small-button"; rename.textContent="Rename"; rename.onclick=()=>{const value=prompt("Dashboard display name:",room.name);if(value&&value.trim()) saveDashboardConfig({action:"renameRoom",roomId:room.id,name:value.trim()}).catch(showOrgError);}; actions.appendChild(rename);
        if(emptyMode){const showBtn=document.createElement("button"); showBtn.className=room.showEmpty===true?"action-button":"small-button"; showBtn.textContent=room.showEmpty===true?"Visible in menu":"Hidden from menu"; showBtn.title="Choose whether this empty room appears in the menu"; showBtn.onclick=()=>saveDashboardConfig({action:"setRoomShowEmpty",roomId:room.id,show:room.showEmpty!==true}).catch(showOrgError); actions.appendChild(showBtn);}
        else{const visibility=document.createElement("button"); visibility.className="small-button"; visibility.textContent=room.hidden?"Show":"Hide"; visibility.onclick=()=>saveDashboardConfig({action:"setRoomHidden",roomId:room.id,hidden:!room.hidden}).catch(showOrgError); actions.appendChild(visibility);}
        const up=document.createElement("button"); up.className="small-button"; up.textContent="↑"; up.disabled=index===0; up.onclick=()=>saveDashboardConfig({action:"moveRoom",roomId:room.id,direction:"up"}).catch(showOrgError); if(!emptyMode)actions.appendChild(up);
        const down=document.createElement("button"); down.className="small-button"; down.textContent="↓"; down.disabled=index===rooms.length-1; down.onclick=()=>saveDashboardConfig({action:"moveRoom",roomId:room.id,direction:"down"}).catch(showOrgError); if(!emptyMode)actions.appendChild(down);
        head.appendChild(actions); card.appendChild(head);
        if(emptyMode){const muted=document.createElement("div");muted.className="room-muted";muted.textContent=room.showEmpty===true?"No devices yet, but this room is shown in the menu because you turned it on.":"No devices yet, so this room is left out of the menu. It appears automatically once a device is added.";card.appendChild(muted);}
        if(room.hidden&&!emptyMode){const muted=document.createElement("div");muted.className="room-muted";muted.textContent="Hidden from dashboard room views (placements are retained).";card.appendChild(muted);}
        const devices=(dashboardConfig.placements||{})[room.id]||[];
        const section=document.createElement("div");section.className="room-devices";
        const heading=document.createElement("div");heading.className="detail-heading";heading.textContent="Devices in this dashboard room";section.appendChild(heading);
        if(!devices.length){const empty=document.createElement("div");empty.className="empty";empty.textContent="No devices placed here.";section.appendChild(empty);}
        devices.forEach(id=>{
            const device=dashboardDevices.find(d=>String(d.id)===String(id));
            const row=document.createElement("div");row.className="placement-row";
            const label=document.createElement("span");label.textContent=device?device.name:("Device "+id+" (not currently authorized)");row.appendChild(label);
            const actions=document.createElement("div");actions.className="room-actions";
            if(device){
                const configure=document.createElement("button");configure.className="small-button";configure.textContent="Configure Controls";configure.onclick=()=>openControlEditor(room.id,String(id));actions.appendChild(configure);
            }
            const remove=document.createElement("button");remove.className="small-button";remove.textContent="Remove from room";remove.onclick=()=>saveDashboardConfig({action:"removePlacement",roomId:room.id,deviceId:String(id)}).catch(showOrgError);actions.appendChild(remove);
            row.appendChild(actions);section.appendChild(row);
        });
        const add=document.createElement("div");add.className="add-placement";
        const select=document.createElement("select");select.className="filter";
        const promptOption=document.createElement("option");promptOption.value="";promptOption.textContent="Select an authorized device to add...";select.appendChild(promptOption);
        dashboardDevices.forEach(d=>{if(!devices.map(String).includes(String(d.id))){const o=document.createElement("option");o.value=String(d.id);o.textContent=d.name+" · "+(d.room||"Unassigned");select.appendChild(o);}});
        const addButton=document.createElement("button");addButton.className="small-button";addButton.textContent="Add Device";addButton.onclick=()=>{if(select.value)saveDashboardConfig({action:"addPlacement",roomId:room.id,deviceId:select.value}).catch(showOrgError);};
        add.appendChild(select);add.appendChild(addButton);section.appendChild(add);card.appendChild(section);return card;
    };
    const emptyRooms=rooms.filter(isEmptyHubitatRoom);
    rooms.filter(r=>!isEmptyHubitatRoom(r)).forEach(room=>list.appendChild(buildRoomAdminCard(room,rooms.indexOf(room),false)));
    if(emptyRooms.length){
        const details=document.createElement("details");details.className="empty-rooms";details.open=emptyRoomsOpen;
        details.addEventListener("toggle",()=>{emptyRoomsOpen=details.open;});
        const summary=document.createElement("summary");summary.textContent="Empty Rooms ("+emptyRooms.length+") · choose which appear in the menu";
        details.appendChild(summary);
        emptyRooms.forEach(room=>details.appendChild(buildRoomAdminCard(room,rooms.indexOf(room),true)));
        list.appendChild(details);
    }
}

function showOrgError(error){alert("Dashboard change could not be saved: "+error.message);}

let activeControlEditor = null;
let editorControls = [];
function placementControlKey(roomId,deviceId){return String(roomId)+"::"+String(deviceId);}
function openControlEditor(roomId,deviceId){
    const room=(dashboardConfig.rooms||[]).find(r=>String(r.id)===String(roomId));
    const device=dashboardDevices.find(d=>String(d.id)===String(deviceId));
    if(!room||!device){alert("Room or device could not be found.");return;}
    const commands=device.commands||[];
    if(!commands.length){alert(device.commandDiscoveryError||"No supported commands were discovered for this device.");return;}
    activeControlEditor={roomId:String(roomId),deviceId:String(deviceId)};
    const mirrored=(dashboardConfig.mirrorSettings||{})[String(deviceId)]===true;
    document.getElementById("mirrorSettings").checked=mirrored;
    let saved=(dashboardConfig.placementControls||{})[placementControlKey(roomId,deviceId)]||[];
    if(mirrored && (dashboardConfig.sharedDeviceControls||{})[String(deviceId)]) saved=dashboardConfig.sharedDeviceControls[String(deviceId)];
    const savedByName=new Map(saved.map(c=>[c.command,c]));
    editorControls=commands.map((command,index)=>{
        const old=savedByName.get(command.name);
        return {command:command.name,label:old?old.label:command.name,visible:old?old.visible===true:false,order:old?Number(old.order):index,parameters:command.parameters||[]};
    }).sort((a,b)=>a.order-b.order);
    document.getElementById("controlEditorTitle").textContent="Configure "+device.name+" · "+room.name;
    renderControlEditor();
    document.getElementById("controlEditor").classList.remove("hidden");
}
function renderControlEditor(){
    const list=document.getElementById("controlEditorList");list.replaceChildren();
    editorControls.forEach((control,index)=>{
        const row=document.createElement("div");row.className="control-row";
        const check=document.createElement("input");check.type="checkbox";check.checked=control.visible;check.title="Show this control";check.addEventListener("change",()=>control.visible=check.checked);row.appendChild(check);
        const info=document.createElement("div");
        const command=document.createElement("div");command.className="control-command";command.textContent=control.command;info.appendChild(command);
        const params=document.createElement("div");params.className="control-params";params.textContent=control.parameters.length?control.parameters.map(p=>(p.name||"Parameter")+" · "+(p.type||"type unknown")).join(", "):"No parameters";info.appendChild(params);row.appendChild(info);
        const label=document.createElement("input");label.type="text";label.maxLength=60;label.value=control.label;label.placeholder="Dashboard label";label.setAttribute("aria-label","Dashboard label for "+control.command);label.addEventListener("input",()=>control.label=label.value);row.appendChild(label);
        const order=document.createElement("div");
        const up=document.createElement("button");up.className="small-button";up.textContent="↑";up.disabled=index===0;up.onclick=()=>{[editorControls[index-1],editorControls[index]]=[editorControls[index],editorControls[index-1]];renderControlEditor();};order.appendChild(up);
        const down=document.createElement("button");down.className="small-button";down.textContent="↓";down.disabled=index===editorControls.length-1;down.onclick=()=>{[editorControls[index+1],editorControls[index]]=[editorControls[index],editorControls[index+1]];renderControlEditor();};order.appendChild(down);
        row.appendChild(order);list.appendChild(row);
    });
}
function closeControlEditor(){document.getElementById("controlEditor").classList.add("hidden");activeControlEditor=null;editorControls=[];}
document.getElementById("controlCancel").addEventListener("click",closeControlEditor);
document.getElementById("controlEditor").addEventListener("click",e=>{if(e.target.id==="controlEditor")closeControlEditor();});
document.getElementById("controlSave").addEventListener("click",()=>{
    if(!activeControlEditor)return;
    const payload={action:"savePlacementControls",roomId:activeControlEditor.roomId,deviceId:activeControlEditor.deviceId,mirror:document.getElementById("mirrorSettings").checked,controls:editorControls.map((c,index)=>({command:c.command,label:(c.label||c.command).trim(),visible:c.visible===true,order:index}))};
    saveDashboardConfig(payload).then(()=>{closeControlEditor();alert("Device controls saved.");}).catch(showOrgError);
});

document.getElementById("createRoomButton").addEventListener("click",()=>{
    const input=document.getElementById("newRoomName"); const name=input.value.trim();
    if(!name){alert("Enter a room name first.");return;}
    saveDashboardConfig({action:"createRoom",name:name}).then(()=>{input.value="";}).catch(showOrgError);
});
document.getElementById("newRoomName").addEventListener("keydown",e=>{if(e.key==="Enter")document.getElementById("createRoomButton").click();});

""" +
        """function dedupeDeviceCommands(device){
    const best=new Map();
    (device.commands||[]).forEach(c=>{
        const cur=best.get(c.name);
        if(!cur||(c.parameters||[]).length<(cur.parameters||[]).length)best.set(c.name,c);
    });
    const seen=new Set();
    device.commands=(device.commands||[]).map(c=>best.get(c.name)).filter(c=>{if(seen.has(c.name))return false;seen.add(c.name);return true;});
    return device;
}
function isFanDevice(device){
    return deviceKind(device)==="fan";
}

function getVisiblePlacementControls(room,deviceId){
    const key=placementControlKey(room.id,deviceId);
    const mirrored=(dashboardConfig.mirrorSettings||{})[String(deviceId)]===true;
    const controls=mirrored?((dashboardConfig.sharedDeviceControls||{})[String(deviceId)]||[]):((dashboardConfig.placementControls||{})[key]||[]);
    return controls.filter(c=>c.visible===true).sort((a,b)=>(a.order||0)-(b.order||0));
}
function renderPlacementControls(room,deviceId,device){
    const visible=getVisiblePlacementControls(room,deviceId);
    if(!visible.length)return null;
    const mirrored=(dashboardConfig.mirrorSettings||{})[String(deviceId)]===true;
    const wrap=document.createElement("div");wrap.className="live-controls";
    const onControl=visible.find(c=>c.command==="on"),offControl=visible.find(c=>c.command==="off");
    const canToggle=onControl&&offControl&&(device.commands||[]).some(c=>c.name==="on")&&(device.commands||[]).some(c=>c.name==="off");
    const consumed=new Set();
    if(canToggle){
        consumed.add("on");consumed.add("off");
        const row=document.createElement("div");row.className="device-toggle";
        addText(row,"device-toggle-label","Power");
        const isOn=String((device.states||{}).switch||"off").toLowerCase()==="on";
        const toggle=document.createElement("button");toggle.type="button";toggle.className="toggle-switch"+(isOn?" is-on":"");toggle.setAttribute("role","switch");toggle.setAttribute("aria-checked",String(isOn));toggle.setAttribute("aria-label",device.name+" power");
        toggle.onclick=()=>{
            const command=toggle.classList.contains("is-on")?"off":"on";
            const requestedState=command==="on";
            toggle.disabled=true;
            fetch(COMMAND_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({roomId:String(room.id),deviceId:String(deviceId),command:command,arguments:[]})})
              .then(r=>r.json().then(data=>({ok:r.ok,data})))
              .then(result=>{
                  if(!result.ok||!result.data.success)throw new Error(result.data.error||"Command failed");
                  toggle.classList.toggle("is-on",requestedState);
                  toggle.setAttribute("aria-checked",String(requestedState));
                  const desiredPowerState=requestedState?"on":"off";
                  pendingPowerStates[String(deviceId)]={value:desiredPowerState,expiresAt:Date.now()+8000};
                  const currentDevice=dashboardDevices.find(d=>String(d.id)===String(deviceId));
                  if(currentDevice){currentDevice.states=currentDevice.states||{};currentDevice.states.switch=desiredPowerState;}
                  renderRoomDashboard(room);
                  setTimeout(()=>loadDevices(),700);
                  setTimeout(()=>loadDevices(),1800);
                  setTimeout(()=>loadDevices(),3500);
              })
              .catch(error=>{console.error("Device toggle failed:",error);toggle.disabled=false;});
        };
        row.appendChild(toggle);wrap.appendChild(row);
    }
    if(isThermostatDevice(device)){
        const thermo=buildThermostatControls(room,deviceId,device,visible);
        if(thermo){wrap.appendChild(thermo.node);thermo.used.forEach(n=>consumed.add(n));}
    }
    const remaining=visible.filter(c=>!consumed.has(c.command));
    if(remaining.length){
        if(!canToggle){const heading=addText(wrap,"detail-heading","Controls"+(mirrored?" · Mirrored":""));}
        remaining.forEach(control=>{
            const meta=(device.commands||[]).find(c=>c.name===control.command);if(!meta)return;
            const parameters=meta.parameters||[];
            const isFan=isFanDevice(device);
            if(isFan&&control.command==="setLevel")return;
            if(isFan&&control.command==="setSpeed"){
                const row=document.createElement("div");row.className="live-control-row fan-speed-row";
                const label=document.createElement("span");label.className="fan-speed-label";label.textContent="Fan speed";row.appendChild(label);
                const currentSpeed=String((device.states||{}).speed||"").toLowerCase();
                const feedback=document.createElement("span");feedback.className="command-feedback";
                ["low","medium","high"].forEach(speed=>{
                    const button=document.createElement("button");button.type="button";button.className="small-button fan-speed-button"+(currentSpeed===speed?" is-selected":"");button.textContent=speed.charAt(0).toUpperCase()+speed.slice(1);button.setAttribute("aria-pressed",String(currentSpeed===speed));
                    button.onclick=()=>{
                        row.querySelectorAll(".fan-speed-button").forEach(b=>{b.disabled=true;});feedback.textContent="Setting speed...";
                        fetch(COMMAND_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({roomId:String(room.id),deviceId:String(deviceId),command:"setSpeed",arguments:[speed]})})
                          .then(r=>r.json().then(data=>({ok:r.ok,data})))
                          .then(result=>{if(!result.ok||!result.data.success)throw new Error(result.data.error||"Command failed");feedback.textContent="";const currentDevice=dashboardDevices.find(d=>String(d.id)===String(deviceId));if(currentDevice){currentDevice.states=currentDevice.states||{};currentDevice.states.speed=speed;}renderRoomDashboard(room);setTimeout(()=>loadDevices(),650);})
                          .catch(error=>{feedback.textContent="Error: "+error.message;row.querySelectorAll(".fan-speed-button").forEach(b=>{b.disabled=false;});});
                    };
                    row.appendChild(button);
                });
                row.appendChild(feedback);wrap.appendChild(row);return;
            }
            const isLevelSlider=control.command==="setLevel"&&parameters.length>=1;
            const isVolumeSlider=control.command==="setVolume"&&parameters.length>=1;
            if(isLevelSlider||isVolumeSlider){
                const row=document.createElement("div");row.className="live-control-row range-control-row";
                const label=document.createElement("div");label.className="range-control-heading";
                const title=document.createElement("span");title.textContent=isVolumeSlider?"Volume":"Brightness";
                const current=document.createElement("span");
                const stateValue=(device.states||{})[isVolumeSlider?"volume":"level"];
                const initial=Math.max(0,Math.min(100,Number.isFinite(Number(stateValue))?Number(stateValue):0));
                current.textContent=Math.round(initial)+"%";label.append(title,current);
                const slider=document.createElement("input");slider.type="range";slider.className="dashboard-range";slider.min="0";slider.max="100";slider.step="1";slider.value=String(initial);
                slider.setAttribute("aria-label",(isVolumeSlider?"Volume":"Brightness")+" for "+device.name);
                const feedback=document.createElement("span");feedback.className="command-feedback range-feedback";
                slider.addEventListener("input",()=>{current.textContent=slider.value+"%";});
                slider.addEventListener("change",()=>{
                    const values=[slider.value];
                    for(let i=1;i<parameters.length;i++)values.push("");
                    slider.disabled=true;feedback.textContent="Sending...";
                    fetch(COMMAND_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({roomId:String(room.id),deviceId:String(deviceId),command:control.command,arguments:values})})
                      .then(r=>r.json().then(data=>({ok:r.ok,data})))
                      .then(result=>{if(!result.ok||!result.data.success)throw new Error(result.data.error||"Command failed");feedback.textContent="";setTimeout(()=>loadDevices(),650);})
                      .catch(error=>{feedback.textContent="Error: "+error.message;})
                      .finally(()=>{slider.disabled=false;});
                });
                row.append(label,slider,feedback);wrap.appendChild(row);return;
            }
            const row=document.createElement("div");row.className="live-control-row";
            const args=[];
            parameters.forEach((param,index)=>{
                const input=document.createElement("input");input.className="control-argument";input.type="text";input.placeholder=param.name||("Parameter "+(index+1));input.setAttribute("aria-label",(param.name||"Parameter")+" for "+(controlLabelText(control)));
                if(param.required)input.required=true;
                row.appendChild(input);args.push(input);
            });
            const button=document.createElement("button");button.className="small-button execute-command";button.textContent=controlLabelText(control);
            const feedback=document.createElement("span");feedback.className="command-feedback";
            button.onclick=()=>{
                const values=args.map(input=>input.value);
                if(args.some((input,index)=>input.required&&!values[index].trim())){feedback.textContent="Enter required values.";return;}
                button.disabled=true;feedback.textContent="Sending...";
                fetch(COMMAND_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({roomId:String(room.id),deviceId:String(deviceId),command:control.command,arguments:values})})
                  .then(r=>r.json().then(data=>({ok:r.ok,data})))
                  .then(result=>{if(!result.ok||!result.data.success)throw new Error(result.data.error||"Command failed");feedback.textContent="";setTimeout(()=>loadDevices(),650);})
                  .catch(error=>{feedback.textContent="Error: "+error.message;})
                  .finally(()=>{button.disabled=false;});
            };
            row.appendChild(button);row.appendChild(feedback);wrap.appendChild(row);
        });
    }
    return wrap;
}

function isLightingEligible(device) {
    const caps=(device.capabilities||[]).map(c=>String(c).toLowerCase());
    if(isFanDevice(device)) return false;
    return caps.includes("switch") || caps.includes("outlet") || caps.includes("switchlevel");
}

function categoryFor(device) {
    const caps = (device.capabilities || []).map(c=>c.toLowerCase());

    if(isFanDevice(device)) return "Fans";
    if(caps.includes("musicplayer")) return "Audio";
    if(caps.includes("thermostat")) return "Climate";
    if(caps.includes("videocamera")) return "Cameras";
    if(caps.includes("lock")) return "Security";
    if(caps.includes("colorcontrol")) return "Lighting";
    if(caps.includes("colortemperature")) return "Lighting";
    if(caps.includes("illuminance") || caps.includes("motionsensor") ||
       caps.includes("contactsensor") || caps.includes("temperaturesensor") ||
       caps.includes("humiditymeasurement") || caps.includes("presenceSensor".toLowerCase()) ||
       caps.includes("powersource")) return "Sensors";
    if(caps.includes("switch") || caps.includes("switchlevel") ||
       caps.includes("actuator")) return "Switches";

    return "Other";
}

function renderFilters() {
    const roomFilter=document.getElementById("roomFilter");
    const categoryFilter=document.getElementById("categoryFilter");

    roomFilter.replaceChildren();
    categoryFilter.replaceChildren();

    function addOption(select,value,label) {
        const option=document.createElement("option");
        option.value=value;
        option.textContent=label;
        select.appendChild(option);
    }

    addOption(roomFilter,"","All Rooms");
    addOption(categoryFilter,"","All Categories");

    [...new Set(dashboardDevices.map(d=>d.room || "Unassigned"))]
        .sort().forEach(room=>addOption(roomFilter,room,room));

    [...new Set(dashboardDevices.map(d=>categoryFor(d)))]
        .sort().forEach(category=>addOption(categoryFilter,category,category));
}

function stateSummary(device) {
    const preferred = [
        "switch","level","color","colorTemperature","hue","saturation",
        "temperature","humidity","motion","contact","presence","lock",
        "thermostatMode","thermostatFanMode","thermostatOperatingState","heatingSetpoint",
        "coolingSetpoint","mute","volume","trackDescription","battery",
        "water","power","energy"
    ];

    const states=device.states || {};
    const caps=(device.capabilities||[]).map(c=>String(c).toLowerCase());
    const isAudio=caps.includes("musicplayer");
    const found=[];

    preferred.forEach(key=>{
        // MusicPlayer devices can expose a generic "level" attribute as well
        // as "volume". On audio cards, level is not a brightness indicator.
        if(isAudio && key==="level") return;
        if(states[key]!==undefined && states[key]!==null &&
           found.length<5) {
            found.push([key,states[key]]);
        }
    });

    return found;
}

function addText(parent,className,value) {
    const element=document.createElement("div");
    element.className=className;
    element.textContent=value;
    parent.appendChild(element);
    return element;
}

function renderDevices() {
    const container=document.getElementById("deviceList");

    const search=document.getElementById("deviceSearch")
        .value.toLowerCase();

    const selectedRoom=document.getElementById("roomFilter").value;
    const selectedCategory=document.getElementById("categoryFilter").value;

    container.replaceChildren();

    const filtered=dashboardDevices.filter(device=>{
        const category=categoryFor(device);

        const searchText=[
            device.name,device.driver,device.room,
            ...(device.capabilities || [])
        ].join(" ").toLowerCase();

        return searchText.includes(search) &&
            (!selectedRoom || device.room===selectedRoom) &&
            (!selectedCategory || category===selectedCategory);
    });

    document.getElementById("inventoryDescription").textContent =
        filtered.length+" matching devices";

    if(!filtered.length) {
        addText(container,"empty","No matching devices found.");
        return;
    }

    filtered.forEach(device=>{
        const card=document.createElement("div");
        card.className="device";

        const main=document.createElement("div");
        main.className="device-main";

        const top=document.createElement("div");
        top.className="device-top";

        addText(top,"device-name",device.name);
        addText(top,"device-category",categoryFor(device));

        main.appendChild(top);

        addText(main,"device-meta",
            "Room: "+(device.room || "Unassigned"));
        const favoriteButton=document.createElement("button");
        favoriteButton.className="small-button";
        favoriteButton.textContent=(dashboardConfig.favorites||[]).map(String).includes(String(device.id))?"★ In Quick Controls":"☆ Add to Quick Controls";
        favoriteButton.onclick=()=>saveDashboardConfig({action:"toggleFavorite",deviceId:String(device.id)}).catch(showOrgError);
        main.appendChild(favoriteButton);
        if(isLightingEligible(device)) {
            const lightingIds=(dashboardConfig.lightingDevices||[]).map(String);
            const lightingButton=document.createElement("button");
            lightingButton.className="small-button";
            lightingButton.textContent=lightingIds.includes(String(device.id))?"✓ On Lighting Dashboard":"＋ Show on Lighting Dashboard";
            lightingButton.onclick=()=>saveDashboardConfig({action:"toggleLightingDevice",deviceId:String(device.id)}).catch(showOrgError);
            main.appendChild(lightingButton);
        }
        if(canChangeKind(device)){
            const typeWrap=document.createElement("label");typeWrap.className="device-type-picker";typeWrap.textContent="Type: ";
            const typeSelect=document.createElement("select");typeSelect.className="filter";typeSelect.title="Choose how the dashboard treats this device";
            [["auto","Auto ("+kindLabel(detectedKind(device))+")"],["light","Light"],["fan","Fan"],["switch","Switch / Outlet"]].forEach(pair=>{const o=document.createElement("option");o.value=pair[0];o.textContent=pair[1];typeSelect.appendChild(o);});
            typeSelect.value=(dashboardConfig.deviceTypes||{})[String(device.id)]||"auto";
            typeSelect.onchange=()=>saveDashboardConfig({action:"setDeviceType",deviceId:String(device.id),type:typeSelect.value}).catch(showOrgError);
            typeWrap.appendChild(typeSelect);main.appendChild(typeWrap);
        }

        const summary=stateSummary(device);

        if(summary.length) {
            const chips=document.createElement("div");
            chips.className="state-list";

            summary.forEach(pair=>{
                const chip=document.createElement("span");
                chip.className="state-chip";
                chip.textContent=pair[0]+": "+pair[1];
                chips.appendChild(chip);
            });

            main.appendChild(chips);
        }

        const details=document.createElement("details");
        const summaryElement=document.createElement("summary");
        summaryElement.textContent="Technical Details";
        details.appendChild(summaryElement);

        const detail=document.createElement("div");
        detail.className="detail-content";

        addText(detail,"detail-heading","Device Information");
        addText(detail,"detail-text","Device ID: "+device.id);
        addText(detail,"detail-text","Driver: "+device.driver);
        addText(detail,"detail-text","Manufacturer: "+(device.manufacturer || "Not reported"));
        addText(detail,"detail-text","Model: "+(device.model || "Not reported"));

        addText(detail,"detail-heading","Capabilities");
        addText(detail,"detail-text",
            (device.capabilities || []).join(", ") || "None reported");

        addText(detail,"detail-heading","Supported Attributes");
        addText(detail,"detail-text",
            (device.attributes || []).join(", ") || "None reported");

        addText(detail,"detail-heading","Supported Commands");
        const commands=device.commands || [];
        if(commands.length) {
            const commandList=document.createElement("div");
            commandList.className="command-list";
            commands.forEach(command=>{
                const item=document.createElement("div");
                item.className="command-item";
                addText(item,"command-name",command.name || "Unnamed command");
                const params=command.parameters || [];
                const paramText=params.length ? params.map(param=>{
                    const pname=param.name || "Parameter";
                    const ptype=param.type || "Unspecified type";
                    const required=param.required ? " · required" : "";
                    const choices=(param.constraints && param.constraints.length) ? " · choices: "+param.constraints.join(", ") : "";
                    return pname+" ("+ptype+required+choices+")";
                }).join("; ") : "No parameters";
                addText(item,"command-params",paramText);
                commandList.appendChild(item);
            });
            detail.appendChild(commandList);
        } else {
            addText(detail,"detail-text",device.commandDiscoveryError || "No supported commands were reported by this device.");
        }
        if(device.commandDiscoveryNote) addText(detail,"command-note",device.commandDiscoveryNote);

        addText(detail,"detail-heading","All Current States");
        addText(detail,"detail-text",
            JSON.stringify(device.states || {},null,2));

        details.appendChild(detail);

        card.appendChild(main);
        card.appendChild(details);
        container.appendChild(card);
    });
}

document.getElementById("deviceSearch")
    .addEventListener("input",renderDevices);

document.getElementById("roomFilter")
    .addEventListener("change",renderDevices);

document.getElementById("categoryFilter")
    .addEventListener("change",renderDevices);

""" +
        """function updateHsmTile(raw){
    const value=document.getElementById("hsmStatus"),detail=document.getElementById("hsmDetail");
    if(!value||!detail)return;
    const status=String(raw||"");
    window.lastHsmStatus=status;if(typeof updateStatusLine==="function")updateStatusLine();if(typeof pageVisible==="function"&&pageVisible("securityPage")&&!securityEditDraft)renderSecurity();
    value.classList.remove("hsm-armed","hsm-disarmed","hsm-pending");
    if(!status){value.textContent="Not available";detail.textContent="Safety Monitor is not installed or not reporting";return;}
    const spaced=status.replace(/([a-z])([A-Z])/g,(m,a,b)=>a+" "+b);
    value.textContent=spaced.charAt(0).toUpperCase()+spaced.slice(1);
    const lower=status.toLowerCase();
    if(lower.startsWith("arming")){value.classList.add("hsm-pending");detail.textContent="Arming in progress";}
    else if(lower.startsWith("armed")){value.classList.add("hsm-armed");detail.textContent="Safety Monitor is armed";}
    else if(lower.indexOf("disarmed")>=0){value.classList.add("hsm-disarmed");detail.textContent="Safety Monitor is disarmed";}
    else detail.textContent="Safety Monitor";
}
function updateHomeDate(){
    const target=document.getElementById("homeDateTime");
    if(!target) return;
    const now=new Date();
    const date=now.toLocaleDateString(undefined,{weekday:"long",month:"long",day:"numeric",year:"numeric"});
    const time=now.toLocaleTimeString(undefined,{hour:"numeric",minute:"2-digit"});
    target.textContent=date+" · "+time;
}
function weatherDescription(code){
    const map={0:["Clear sky","☀️"],1:["Mainly clear","🌤️"],2:["Partly cloudy","⛅"],3:["Overcast","☁️"],45:["Fog","🌫️"],48:["Rime fog","🌫️"],51:["Light drizzle","🌦️"],53:["Drizzle","🌦️"],55:["Heavy drizzle","🌧️"],56:["Freezing drizzle","🌧️"],57:["Freezing drizzle","🌧️"],61:["Light rain","🌦️"],63:["Rain","🌧️"],65:["Heavy rain","🌧️"],66:["Freezing rain","🌧️"],67:["Heavy freezing rain","🌧️"],71:["Light snow","🌨️"],73:["Snow","🌨️"],75:["Heavy snow","❄️"],77:["Snow grains","🌨️"],80:["Rain showers","🌦️"],81:["Rain showers","🌧️"],82:["Heavy showers","⛈️"],85:["Snow showers","🌨️"],86:["Heavy snow showers","❄️"],95:["Thunderstorms","⛈️"],96:["Thunderstorms with hail","⛈️"],99:["Severe thunderstorms","⛈️"]};
    return map[Number(code)]||["Conditions unavailable","🌡️"];
}
function loadWeather(latitude,longitude){
    const set=(id,value)=>{const el=document.getElementById(id);if(el)el.textContent=value;};
    const forecast=document.getElementById("weatherForecast");
    if(!Number.isFinite(Number(latitude))||!Number.isFinite(Number(longitude))){
        set("weatherConditions","Set your hub location in Hubitat");
        set("weatherUpdated","Weather location unavailable");
        return;
    }
    const url="https://api.open-meteo.com/v1/forecast?latitude="+encodeURIComponent(latitude)+"&longitude="+encodeURIComponent(longitude)+"&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day&wind_speed_unit=mph&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&forecast_days=5&timezone=auto&temperature_unit=fahrenheit";
    fetch(url,{cache:"no-store"}).then(r=>{if(!r.ok)throw new Error("Weather service HTTP "+r.status);return r.json();}).then(data=>{
        const current=data.current||{},daily=data.daily||{};
        const today=weatherDescription(current.weather_code);
        let wIcon=today[1],wText=today[0];
        const wc=Number(current.weather_code);
        if(wc<=2&&Number(current.wind_speed_10m)>=20){wIcon=String.fromCodePoint(0x1F4A8);wText="Windy";}
        else if(wc===0&&current.is_day===0){wIcon=String.fromCodePoint(0x1F319);wText="Clear";}
        window.currentWeather={icon:wIcon,text:wText};
        set("weatherIcon",wIcon);
        set("weatherTemperature",Math.round(Number(current.temperature_2m))+"°F");
        set("weatherConditions",wText);
        set("weatherFeelsLike","Feels like "+Math.round(Number(current.apparent_temperature))+"°F");
        if(daily.temperature_2m_max&&daily.temperature_2m_min){
            set("weatherTodayRange","Today: H "+Math.round(daily.temperature_2m_max[0])+"° · L "+Math.round(daily.temperature_2m_min[0])+"° · Rain "+(daily.precipitation_probability_max?.[0]??"--")+"%");
        }
        if(forecast){
            forecast.replaceChildren();
            (daily.time||[]).slice(1,5).forEach((date,index)=>{
                const i=index+1,day=document.createElement("div");day.className="weather-day";
                const label=document.createElement("div");label.textContent=new Date(date+"T12:00:00").toLocaleDateString(undefined,{weekday:"short"});
                const icon=document.createElement("div");icon.className="weather-day-icon";icon.textContent=weatherDescription(daily.weather_code?.[i])[1];
                const temps=document.createElement("div");temps.className="weather-day-temp";temps.textContent=Math.round(daily.temperature_2m_max?.[i])+"° / "+Math.round(daily.temperature_2m_min?.[i])+"°";
                day.append(label,icon,temps);forecast.appendChild(day);
            });
        }
        set("weatherUpdated","Forecast updated "+new Date().toLocaleTimeString(undefined,{hour:"numeric",minute:"2-digit"}));
    }).catch(error=>{set("weatherConditions","Weather unavailable");set("weatherUpdated",error.message);console.warn("Weather request failed:",error);});
}

function loadExternalScript(url){return new Promise((resolve,reject)=>{const existing=Array.from(document.scripts).find(s=>s.src===url);if(existing){if(existing.dataset.loaded==="true")resolve();else{existing.addEventListener("load",resolve,{once:true});existing.addEventListener("error",reject,{once:true});}return;}const script=document.createElement("script");script.src=url;script.async=true;script.onload=()=>{script.dataset.loaded="true";resolve();};script.onerror=reject;document.head.appendChild(script);});}
function initializeWeatherRadar(latitude,longitude){
    const host=document.getElementById("weatherRadarMap");if(!host||!Number.isFinite(latitude)||!Number.isFinite(longitude))return;
    if(!weatherRadarMap){
        host.innerHTML="";
        loadExternalScript("https://unpkg.com/leaflet@1.9.4/dist/leaflet.js").then(()=>{
            if(!document.getElementById("weatherRadarMap"))return;
            weatherRadarMap=L.map("weatherRadarMap",{zoomControl:true,scrollWheelZoom:true}).setView([latitude,longitude],8);
            L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",{maxZoom:18,attribution:"&copy; OpenStreetMap contributors"}).addTo(weatherRadarMap);
            fetchWeatherRadarFrames();if(!window.weatherRadarRefreshTimer)window.weatherRadarRefreshTimer=setInterval(fetchWeatherRadarFrames,300000);setTimeout(()=>weatherRadarMap&&weatherRadarMap.invalidateSize(),250);
        }).catch(()=>{host.textContent="Unable to load the radar map library. Check the dashboard's internet access.";});
    }else{weatherRadarMap.setView([latitude,longitude],8);setTimeout(()=>weatherRadarMap.invalidateSize(),150);}
}
function fetchWeatherRadarFrames(){
    if(weatherRadarLoading)return;weatherRadarLoading=true;
    fetch("https://api.rainviewer.com/public/weather-maps.json",{cache:"no-store"}).then(r=>{if(!r.ok)throw new Error("Radar service HTTP "+r.status);return r.json();}).then(data=>{
        const frames=(data.radar&&data.radar.past)||[];if(!frames.length)throw new Error("No recent radar frames are available.");
        weatherRadarFrames=frames;weatherRadarPosition=frames.length-1;showWeatherRadarFrame(weatherRadarPosition);
        const stamp=document.getElementById("radarTimestamp");if(stamp)stamp.textContent="Latest frame · "+new Date(frames[weatherRadarPosition].time*1000).toLocaleTimeString([], {hour:"numeric",minute:"2-digit"});
    }).catch(e=>{const stamp=document.getElementById("radarTimestamp");if(stamp)stamp.textContent="Radar unavailable: "+e.message;}).finally(()=>weatherRadarLoading=false);
}
function showWeatherRadarFrame(index){
    if(!weatherRadarMap||!weatherRadarFrames.length)return;
    weatherRadarPosition=(index+weatherRadarFrames.length)%weatherRadarFrames.length;
    const frame=weatherRadarFrames[weatherRadarPosition];
    if(weatherRadarLayer)weatherRadarMap.removeLayer(weatherRadarLayer);
    const tileUrl="https://tilecache.rainviewer.com"+frame.path+"/256/{z}/{x}/{y}/2/1_1.png";
    weatherRadarLayer=L.tileLayer(tileUrl,{opacity:0.72,maxNativeZoom:7,maxZoom:12,tileSize:256,attribution:"Radar &copy; <a href=\\\"https://www.rainviewer.com/\\\" target=\\\"_blank\\\">RainViewer</a>"}).addTo(weatherRadarMap);
    const stamp=document.getElementById("radarTimestamp");if(stamp)stamp.textContent=new Date(frame.time*1000).toLocaleTimeString([], {hour:"numeric",minute:"2-digit"})+" · "+(weatherRadarPosition+1)+" / "+weatherRadarFrames.length;
}
function stopWeatherRadar(){if(weatherRadarTimer){clearInterval(weatherRadarTimer);weatherRadarTimer=null;}const b=document.getElementById("radarPlay");if(b)b.textContent="▶ Play";}
document.getElementById("radarPrevious").addEventListener("click",()=>{stopWeatherRadar();showWeatherRadarFrame(weatherRadarPosition-1);});
document.getElementById("radarNext").addEventListener("click",()=>{stopWeatherRadar();showWeatherRadarFrame(weatherRadarPosition+1);});
document.getElementById("radarPlay").addEventListener("click",()=>{if(weatherRadarTimer){stopWeatherRadar();return;}const b=document.getElementById("radarPlay");if(b)b.textContent="Ⅱ Pause";weatherRadarTimer=setInterval(()=>showWeatherRadarFrame(weatherRadarPosition+1),650);});

function updateHomeGlance(){
    updateStatusLine();
    const has=(d,c)=>Array.isArray(d.capabilities)&&d.capabilities.includes(c);
    const state=(d,k)=>((d.states||{})[k]===undefined?"":String(d.states[k]));
    const lights=dashboardDevices.filter(d=>has(d,"Switch")&&!isFanDevice(d)&&(has(d,"SwitchLevel")||has(d,"ColorControl")||has(d,"ColorTemperature")||has(d,"Bulb")));
    const lightsOn=lights.filter(d=>state(d,"switch").toLowerCase()==="on").length;
    document.getElementById("glanceLighting").textContent=lightsOn+" / "+lights.length+" on";
    document.getElementById("glanceLightingDetail").textContent=lights.length?lights.length+" authorized lighting devices":"No lighting devices authorized";

    const audio=dashboardDevices.filter(d=>has(d,"MusicPlayer"));
    const playing=audio.filter(audioIsPlaying).length;
    document.getElementById("glanceAudio").textContent=playing+" playing";
    document.getElementById("glanceAudioDetail").textContent=audio.length?audio.length+" audio zones":"No music players authorized";

    const temps=dashboardDevices.filter(d=>has(d,"TemperatureMeasurement")||has(d,"Thermostat"));
    const values=temps.map(d=>({name:d.name,value:state(d,"temperature")||state(d,"temperatureMeasurement")})).filter(x=>x.value!=="");
    document.getElementById("glanceClimate").textContent=values.length?values.map(x=>x.value+"°").join(" · "):"--";
    document.getElementById("glanceClimateDetail").textContent=temps.length?temps.length+" climate devices · "+values.length+" reporting temperature":"No climate devices authorized";

    const locks=dashboardDevices.filter(d=>has(d,"Lock"));
    const unlocked=locks.filter(d=>state(d,"lock").toLowerCase()==="unlocked").length;
    const motions=dashboardDevices.filter(d=>has(d,"MotionSensor"));
    const active=motions.filter(d=>state(d,"motion").toLowerCase()==="active").length;
    const contacts=dashboardDevices.filter(d=>has(d,"ContactSensor"));
    const open=contacts.filter(d=>state(d,"contact").toLowerCase()==="open").length;
    document.getElementById("glanceSecurity").textContent=locks.length+(locks.length===1?" lock":" locks")+" · "+active+" motion";
    document.getElementById("glanceSecurityDetail").textContent=(unlocked?unlocked+" unlocked · ":"All reported locks secured · ")+active+" active motion · "+open+(open===1?" open contact":" open contacts");
    renderHomeQuickControls();
}

function renderHomeQuickControls(){
    const target=document.getElementById("homeQuickControls");
    if(!target)return;
    target.replaceChildren();
    const favorites=(dashboardConfig.favorites||[]).map(String);
    const chosen=dashboardDevices.filter(d=>favorites.includes(String(d.id)));
    if(!chosen.length){addText(target,"empty","No favorites yet. Open Device Inventory and select ‘Add to Quick Controls’ on devices you use often.");return;}
    chosen.forEach(device=>{
        const placement=Object.entries(dashboardConfig.placements||{}).find(([rid,ids])=>(ids||[]).map(String).includes(String(device.id)));
""" +
        """        if(!placement)return;
        const roomId=placement[0];
        const room=(dashboardConfig.rooms||[]).find(r=>String(r.id)===String(roomId));
        const mirrored=(dashboardConfig.mirrorSettings||{})[String(device.id)]===true;
        const controls=mirrored?((dashboardConfig.sharedDeviceControls||{})[String(device.id)]||[]):((dashboardConfig.placementControls||{})[roomId+"::"+device.id]||[]);
        const visible=controls.filter(c=>c.visible===true).sort((a,b)=>(a.order||0)-(b.order||0));
        const card=document.createElement("div");card.className="device";
        addText(card,"device-name",device.name);
        addText(card,"device-meta",room?room.name:"Dashboard room");
        if(!visible.length){addText(card,"empty","No visible commands configured for this placement. Configure controls under Rooms.");}
        visible.forEach(control=>{
            const meta=(device.commands||[]).find(c=>c.name===control.command);if(!meta)return;
            const row=document.createElement("div");row.className="live-control-row";
            const args=[];
            (meta.parameters||[]).forEach((param,index)=>{const input=document.createElement("input");input.className="control-argument";input.type="text";input.placeholder=param.name||("Parameter "+(index+1));input.setAttribute("aria-label",(param.name||"Parameter")+" for "+control.command);if(param.required)input.required=true;row.appendChild(input);args.push(input);});
            const button=document.createElement("button");button.className="small-button";button.textContent=controlLabelText(control);
            const feedback=document.createElement("span");feedback.className="command-feedback";
            button.onclick=()=>{const values=args.map(x=>x.value);if(args.some((x,i)=>x.required&&!values[i].trim())){feedback.textContent="Enter required values.";return;}button.disabled=true;feedback.textContent="Sending...";fetch(COMMAND_URL,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({roomId:roomId,deviceId:String(device.id),command:control.command,arguments:values})}).then(r=>r.json().then(data=>({ok:r.ok,data}))).then(result=>{if(!result.ok||!result.data.success)throw new Error(result.data.error||"Command failed");feedback.textContent="Command sent";setTimeout(loadDevices,800);}).catch(e=>feedback.textContent="Error: "+e.message).finally(()=>button.disabled=false);};
            row.appendChild(button);row.appendChild(feedback);card.appendChild(row);
        });
        target.appendChild(card);
    });
}

function loadCalendarDevices(){
    const select=document.getElementById("calendarDeviceSelect");
    if(!select)return;
    fetch(CALENDAR_DEVICES_URL,{cache:"no-store"}).then(r=>{if(!r.ok)throw new Error("HTTP "+r.status);return r.json();}).then(data=>{
        calendarDevices=data.devices||[];
        const selected=String((dashboardConfig||{}).calendarDeviceId||"");
        select.replaceChildren();
        const none=document.createElement("option");none.value="";none.textContent="Select a Calendar View 2.0 device";select.appendChild(none);
        calendarDevices.forEach(d=>{const o=document.createElement("option");o.value=String(d.id);o.textContent=d.label+(d.typeName?" — "+d.typeName:"");select.appendChild(o);});
        select.value=selected;
        document.getElementById("calendarSettingsFeedback").textContent=calendarDevices.length?"Found "+calendarDevices.length+" calendar-compatible device candidate(s).":"No switch-capable devices were found on this hub.";
        renderCalendarSelection();
    }).catch(e=>{select.innerHTML="<option value=''>Unable to load calendar devices</option>";document.getElementById("calendarSettingsFeedback").textContent="Could not load devices: "+e.message;});
}
function renderCalendarSelection(){
    const selectedId=String((dashboardConfig||{}).calendarDeviceId||"");
    const device=calendarDevices.find(d=>String(d.id)===selectedId);
    const calSummary=device?"Connected device: "+device.label:"Choose your Calendar View 2.0 device in Settings to connect your family calendar.";
    document.getElementById("homeCalendarSummary").textContent=calSummary;
    const pageSummary=document.getElementById("calendarPageSummary");if(pageSummary)pageSummary.textContent=calSummary;
    if(device) loadCalendarFrame();
    else {
        const target=document.getElementById("homeCalendarEvents");
        target.className="empty";
        target.textContent="Calendar will appear here after the connection is configured.";
    }
}
function buildAgendaFrame(frameHtml){
    const box=document.getElementById("homeAgendaEvents");if(!box)return;
    const text=String(frameHtml||"");
    let at=text.indexOf("src='");let quote="'";
    if(at<0){at=text.indexOf('src="');quote='"';}
    if(at<0){box.className="agenda-frame empty";box.textContent="The calendar frame has no address to show.";return;}
    const startAt=at+5,endAt=text.indexOf(quote,startAt);
    if(endAt<0)return;
    let url;
    try{url=new URL(text.slice(startAt,endAt).split("&amp;").join("&"));}catch(e){box.className="agenda-frame empty";box.textContent="The calendar address could not be read.";return;}
    const wanted={mode:"AGENDA",showNav:"0",showDate:"0",showPrint:"0",showTabs:"0",showCalendars:"0",showTz:"0",showTitle:"0"};
    Object.keys(wanted).forEach(k=>url.searchParams.set(k,wanted[k]));
    url.searchParams.delete("height");
    const next=url.toString();
    const existing=box.querySelector("iframe");
    if(existing&&existing.dataset.base===next)return;
    box.className="agenda-frame has-frame";box.textContent="";
    const frame=document.createElement("iframe");
    frame.dataset.base=next;frame.src=next;frame.title="Today's agenda";frame.setAttribute("loading","lazy");
    box.appendChild(frame);
}
setInterval(()=>{const fr=document.querySelector("#homeAgendaEvents iframe");if(fr&&fr.dataset.base&&!document.hidden)fr.src=fr.dataset.base;},900000);
function loadCalendarFrame(){
    const targets=["homeCalendarEvents","calendarPageEvents"].map(id=>document.getElementById(id)).filter(Boolean);
    if(!targets.length) return;
    targets.forEach(t=>{if(t.className!=="calendar-frame"){t.className="empty";t.textContent="Loading your family calendar...";}});
    fetch(CALENDAR_FRAME_URL,{cache:"no-store"})
      .then(response=>{if(!response.ok) throw new Error("HTTP "+response.status); return response.json();})
      .then(data=>{
          if(!data.success || !data.frame){
              targets.forEach(t=>{t.className="empty";t.textContent=data.error || "The selected calendar device has not published its myFrame content yet. Try refreshing Calendar View 2.0 in Hubitat.";});
              return;
          }
          targets.forEach(t=>{t.className="calendar-frame";t.innerHTML=data.frame;});
          buildAgendaFrame(data.frame);
      })
      .catch(error=>{
          targets.forEach(t=>{t.className="empty";t.textContent="Unable to load the calendar: "+error.message;});
      });
}
const saveCalendarButton = document.getElementById("saveCalendarDevice");
if (saveCalendarButton) {
    saveCalendarButton.addEventListener("click", async (event) => {
        event.preventDefault();
        const select = document.getElementById("calendarDeviceSelect");
        const feedback = document.getElementById("calendarSettingsFeedback");
        const deviceId = select ? select.value : "";
        const originalText = saveCalendarButton.textContent;
        saveCalendarButton.disabled = true;
        saveCalendarButton.textContent = "Saving...";
        feedback.textContent = "Saving calendar device selection...";
        try {
            const response = await fetch(CONFIG_SAVE_URL, {
                method: "POST",
                headers: {"Content-Type": "application/json", "Accept": "application/json"},
                body: JSON.stringify({action: "saveCalendarDevice", deviceId: deviceId})
            });
            const responseText = await response.text();
            let data;
            try { data = JSON.parse(responseText); }
            catch (parseError) { throw new Error("Hubitat returned a non-JSON response (HTTP " + response.status + "). Check the app logs."); }
            if (!response.ok || !data.success) {
                throw new Error(data.error || ("Save failed (HTTP " + response.status + ")."));
            }
            dashboardConfig = data.config || dashboardConfig;
            feedback.textContent = deviceId ? "Calendar device selection saved successfully." : "Calendar device selection cleared.";
            renderCalendarSelection();
        } catch (error) {
            feedback.textContent = "Unable to save calendar device: " + error.message;
        } finally {
            saveCalendarButton.disabled = false;
            saveCalendarButton.textContent = originalText;
        }
    });
}
updateHomeDate();
setInterval(updateHomeDate,60000);

function loadStatus() {
    if(statusRefreshInFlight)return;
    statusRefreshInFlight=true;
    fetch(STATUS_URL,{cache:"no-store"})
    .then(response=>{
        if(!response.ok) throw new Error("HTTP "+response.status);
        return response.json();
    })
    .then(data=>{
        dashboardRooms=data.rooms || [];
        dashboardHomeName=(data.homeName || "Home").trim() || "Home";
        if(!activeRoomDashboardId && !document.getElementById("homePage").classList.contains("hidden")) {
            document.getElementById("pageTitle").textContent=dashboardHomeName;
        }
        const locationKey=String(data.latitude)+","+String(data.longitude);
        if(weatherLocationKey!==locationKey){weatherLocationKey=locationKey;loadWeather(data.latitude,data.longitude);weatherRadarLocation={latitude:Number(data.latitude),longitude:Number(data.longitude)};if(Number.isFinite(weatherRadarLocation.latitude)&&Number.isFinite(weatherRadarLocation.longitude))initializeWeatherRadar(weatherRadarLocation.latitude,weatherRadarLocation.longitude);}

        document.getElementById("connection").textContent =
            "● Connected to Hubitat";

        document.getElementById("hubStatus").textContent="Online";

        document.getElementById("hubVersion").textContent =
            "Platform "+(data.platformVersion || "Unknown");

        document.getElementById("roomCount").textContent =
            (dashboardConfig.rooms&&dashboardConfig.rooms.length)?visibleDashboardRooms().length:dashboardRooms.length;
        document.getElementById("deviceCount").textContent = dashboardDevices.length;

        document.getElementById("currentMode").textContent =
            data.mode || "Not set";
        updateHsmTile(data.hsmStatus);
        window.hubModes=Array.isArray(data.modes)?data.modes:[];
        if(window.currentModeName!==(data.mode||"")){window.currentModeName=data.mode||"";updateStatusLine();if(pageVisible("favoritesPage")&&!favEditDraft)renderFavorites();}
        thermostatScale=data.tempScale||"F";

    })
    .catch(error=>{
        document.getElementById("connection").textContent =
            "● Connection error";

        document.getElementById("hubStatus").textContent="Unavailable";
        console.error("Status error:",error);
    }).finally(()=>{statusRefreshInFlight=false;});
}

function refreshDeviceStates() {
    fetch(DEVICE_STATES_URL,{cache:"no-store"})
    .then(response=>{
        if(!response.ok) throw new Error("HTTP "+response.status);
        return response.json();
    })
    .then(data=>{
        const updates=data.devices||[];
        if(!updates.length)return;
        const byId=new Map(updates.map(device=>[String(device.id),device.states||{}]));
        dashboardDevices.forEach(device=>{
            const latest=byId.get(String(device.id));
            if(!latest)return;
            device.states=Object.assign({},device.states||{},latest);
            const pending=pendingPowerStates[String(device.id)];
            if(pending){
                const actual=String(device.states.switch||"").toLowerCase();
                if(actual===pending.value)delete pendingPowerStates[String(device.id)];
                else if(Date.now()<pending.expiresAt)device.states.switch=pending.value;
                else delete pendingPowerStates[String(device.id)];
            }
        });
        updateHomeGlance();
        if(!document.getElementById("lightingPage").classList.contains("hidden"))renderLightingDashboard();
        if(pageVisible("securityPage")&&!securityEditDraft)renderSecurity();
        if(pageVisible("favoritesPage")&&!favEditDraft&&Date.now()>thermoHoldUntil)renderFavorites();
        if(!document.getElementById("entertainmentPage").classList.contains("hidden")&&!entertainmentEditDraft)renderEntertainment();
        if(!document.getElementById("climatePage").classList.contains("hidden")&&!climateEditDraft&&Date.now()>thermoHoldUntil)renderClimate();
        if(activeRoomDashboardId&&Date.now()>thermoHoldUntil){
            const room=(dashboardConfig.rooms||[]).find(r=>String(r.id)===String(activeRoomDashboardId));
            if(room)renderRoomDashboard(room);
        }
        const inventory=document.getElementById("deviceList");
        if(inventory && !document.getElementById("inventoryPage").classList.contains("hidden"))renderDevices();
    })
    .catch(error=>console.warn("Device state refresh failed:",error));
}

function loadDevices() {
    fetch(DEVICES_URL,{cache:"no-store"})
    .then(response=>{
        if(!response.ok) throw new Error("HTTP "+response.status);
        return response.json();
    })
    .then(data=>{
        dashboardDevices=(data.devices || []).map(dedupeDeviceCommands);
        const now=Date.now();
        dashboardDevices.forEach(device=>{
            const pending=pendingPowerStates[String(device.id)];
            if(!pending)return;
            const actual=String((device.states||{}).switch||"").toLowerCase();
            if(actual===pending.value){delete pendingPowerStates[String(device.id)];}
            else if(now<pending.expiresAt){device.states=device.states||{};device.states.switch=pending.value;}
            else{delete pendingPowerStates[String(device.id)];}
        });

        document.getElementById("deviceCount").textContent =
            data.count || 0;

        document.getElementById("inventoryCount").textContent =
            data.count || 0;

        renderFilters();
        renderDevices();
        updateHomeGlance();
        renderLightingDashboard();
        if(pageVisible("securityPage")&&!securityEditDraft)renderSecurity();
        if(pageVisible("favoritesPage")&&!favEditDraft&&Date.now()>thermoHoldUntil)renderFavorites();
        renderCalendarSelection();
        if(dashboardConfig.rooms && dashboardConfig.rooms.length){renderDashboardRoomList();renderRoomDashboardNavigation();if(activeRoomDashboardId){const room=(dashboardConfig.rooms||[]).find(r=>String(r.id)===activeRoomDashboardId);if(room)renderRoomDashboard(room);}}
    })
    .catch(error=>{
        document.getElementById("deviceList").textContent =
            "Unable to load devices. Check device authorization.";

        console.error("Device error:",error);
    });
}

loadStatus();
loadDevices();
setInterval(refreshDeviceStates,5000);
setInterval(loadStatus,5000);
loadConfig();
loadCalendarDevices();

</script>
</body>
</html>"""

    render contentType: "text/html",
           data: html,
           status: 200
}

/* =================================================
   DASHBOARD-OWNED ORGANIZATION
================================================= */

String detectDeviceKind(dev) {
    Set caps = []
    try { caps = (dev.getCapabilities() ?: []).collect { it.name?.toString()?.toLowerCase() }.findAll { it } as Set } catch (ignored) {}
    if (caps.contains("fancontrol")) return "fan"
    if (caps.contains("thermostat")) return "thermostat"
    if (caps.contains("musicplayer")) return "audio"
    if (caps.contains("lock")) return "lock"
    if (caps.contains("switch") && caps.any { it in ["switchlevel", "colorcontrol", "colortemperature", "bulb"] }) return "light"
    if (caps.any { it in ["switch", "outlet"] }) return "switch"
    return "other"
}

String effectiveDeviceKind(dev, Map cfg) {
    String typeOverride = null
    try { typeOverride = (cfg?.deviceTypes instanceof Map) ? cfg.deviceTypes[dev.id?.toString()]?.toString() : null } catch (ignored) {}
    if (typeOverride in ["light", "fan", "switch"]) return typeOverride
    return detectDeviceKind(dev)
}

List defaultControlsFor(dev, Map cfg) {
    Set names = []
    try { names = (getDeviceCommandMetadata(dev).commands ?: []).collect { it.name?.toString() } as Set } catch (ignored) {}
    String kind = effectiveDeviceKind(dev, cfg)
    List wanted = []
    if (kind == "thermostat") wanted = ["setHeatingSetpoint", "setCoolingSetpoint", "setThermostatMode", "setThermostatFanMode"]
    else if (kind == "fan") wanted = ["on", "off", "setSpeed"]
    else if (kind == "light") wanted = ["on", "off", "setLevel"]
    else if (kind == "switch") wanted = ["on", "off"]
    List out = []
    wanted.each { n ->
        if (names.contains(n)) out << [command:n, label:n, visible:true, order:out.size()]
    }
    return out
}

// Gives every placement that has never been configured the default controls for its device type.
// Placements the user has customized are left alone.
void applyDefaultPlacementControls(Map cfg) {
    if (!(cfg.placementControls instanceof Map)) cfg.placementControls = [:]
    if (!(cfg.mirrorSettings instanceof Map)) cfg.mirrorSettings = [:]
    if (!(cfg.sharedDeviceControls instanceof Map)) cfg.sharedDeviceControls = [:]
    if (!(cfg.defaultControlKeys instanceof Collection)) cfg.defaultControlKeys = []
    Map devicesById = null
    (cfg.placements ?: [:]).each { rid, ids ->
        if (!(ids instanceof Collection)) return
        ids.each { rawId ->
            String did = rawId.toString()
            String key = rid.toString() + "::" + did
            if (cfg.placementControls.containsKey(key)) return
            if (cfg.mirrorSettings[did] == true && cfg.sharedDeviceControls[did] instanceof Collection) {
                cfg.placementControls[key] = cfg.sharedDeviceControls[did].collect { new LinkedHashMap(it) }
                return
            }
            if (devicesById == null) devicesById = getAuthorizedDevices().collectEntries { [(it.id.toString()): it] }
            def dev = devicesById[did]
            if (!dev) return
            cfg.placementControls[key] = defaultControlsFor(dev, cfg)
            if (!cfg.defaultControlKeys.contains(key)) cfg.defaultControlKeys << key
        }
    }
}

def ensureDashboardConfig() {
    Map cfg = state.dashboardConfig instanceof Map ? state.dashboardConfig : [:]
    if (!(cfg.rooms instanceof List)) cfg.rooms = []
    if (!(cfg.placements instanceof Map)) cfg.placements = [:]
    if (!(cfg.lightingDevices instanceof Collection)) cfg.lightingDevices = []
    if (!(cfg.roomLayouts instanceof Map)) cfg.roomLayouts = [:]
    if (!(cfg.homeLayout instanceof List) || !cfg.homeLayout) {
        cfg.homeLayout = [[type:"component",id:"statusline",visible:true,colSpan:6,rowSpan:1],[type:"component",id:"lighting",visible:true],[type:"component",id:"audio",visible:true],[type:"component",id:"climate",visible:true],[type:"component",id:"security",visible:true],[type:"component",id:"weather",visible:true],[type:"component",id:"radar",visible:true,colSpan:3,rowSpan:1],[type:"component",id:"agenda",visible:true,colSpan:2,rowSpan:3],[type:"component",id:"calendar",visible:false,colSpan:6,rowSpan:1],[type:"component",id:"connection",visible:false],[type:"component",id:"rooms",visible:true],[type:"component",id:"devices",visible:false],[type:"component",id:"mode",visible:true],[type:"component",id:"hsm",visible:true],[type:"component",id:"quickControls",visible:true]]
    }
    if (!(cfg.homeLayoutLineCount instanceof Number) || cfg.homeLayoutLineCount < 1) cfg.homeLayoutLineCount = 2
    List hubitatRooms = []
    try { hubitatRooms = getRooms() ?: [] } catch (ignored) {}
    hubitatRooms.each { room ->
        String rid = "hubitat_${room.id}"
        if (!cfg.rooms.any { it.id?.toString() == rid }) {
            cfg.rooms << [id:rid, name:(room.name?.toString() ?: "Unnamed Room"), source:"hubitat", hidden:false, order:cfg.rooms.size()]
            cfg.placements[rid] = []
        }
    }
    // Seed each newly authorized device into its matching Hubitat room once.
    // A recorded seed prevents a user-removed placement from being recreated.
    if (!(cfg.seededDeviceIds instanceof Collection)) cfg.seededDeviceIds = []
    getAuthorizedDevices().each { dev ->
        String deviceId = dev.id.toString()
        if (!cfg.seededDeviceIds.collect { it.toString() }.contains(deviceId)) {
            String roomName = dev.getRoomName()?.toString()
            def matchingRoom = hubitatRooms.find { it.name?.toString() == roomName }
            if (matchingRoom) {
                String roomId = "hubitat_${matchingRoom.id}"
                if (cfg.rooms.any { it.id?.toString() == roomId }) {
                    List ids = (cfg.placements[roomId] instanceof Collection) ? cfg.placements[roomId].collect { it.toString() } : []
                    if (!ids.contains(deviceId)) ids << deviceId
                    cfg.placements[roomId] = ids
                }
            }
            cfg.seededDeviceIds << deviceId
        }
    }
    if (!(cfg.placementControls instanceof Map)) cfg.placementControls = [:]
    if (!(cfg.mirrorSettings instanceof Map)) cfg.mirrorSettings = [:]
    if (!(cfg.sharedDeviceControls instanceof Map)) cfg.sharedDeviceControls = [:]
    if (!(cfg.deviceTypes instanceof Map)) cfg.deviceTypes = [:]
    if (!(cfg.featureLayouts instanceof Map)) cfg.featureLayouts = [:]
    if (!(cfg.shortcuts instanceof List)) cfg.shortcuts = []
    if (cfg.homeCleanupV1 != true) {
        // One-time tidy of an existing Home layout: add the status bar on top and hide the maintenance tiles.
        try {
            List layoutItems = (cfg.homeLayout instanceof List) ? (cfg.homeLayout as List) : []
            boolean hasPositions = layoutItems.any { it instanceof Map && it.row != null }
            if (hasPositions && !layoutItems.any { it instanceof Map && it.id == "statusline" }) {
                layoutItems.each { item ->
                    if (!(item instanceof Map)) return
                    item.row = ((item.row ?: 1) as Integer) + 1
                    if (item.id in ["connection", "devices"]) item.visible = false
                    if (item.components instanceof List) item.components.each { m -> if (m instanceof Map && m.id in ["connection", "devices"]) m.visible = false }
                }
                layoutItems.add(0, [type:"component", id:"statusline", visible:true, row:1, col:1, colSpan:6, rowSpan:1])
                cfg.homeLayout = layoutItems
            }
        } catch (e) { log.warn "Home layout tidy skipped: ${e.message}" }
        cfg.homeCleanupV1 = true
    }
    if (cfg.homeAgendaV1 != true) {
        // One-time: add the Today's Agenda tile where the large Home calendar sat, and hide the large one (still available on the Family Calendar page).
        try {
            List layoutItems = (cfg.homeLayout instanceof List) ? (cfg.homeLayout as List) : []
            boolean hasPositions = layoutItems.any { it instanceof Map && it.row != null }
            if (hasPositions && !layoutItems.any { it instanceof Map && it.id == "agenda" }) {
                Map cal = layoutItems.find { it instanceof Map && it.id == "calendar" } as Map
                int calRow = cal ? ((cal.row ?: 1) as Integer) : (layoutItems.collect { it instanceof Map ? (((it.row ?: 1) as Integer) + ((it.rowSpan ?: 1) as Integer)) : 1 }.max() ?: 1)
                int calRows = cal ? Math.max(3, Math.min(6, ((cal.rowSpan ?: 3) as Integer))) : 3
                if (cal) cal.visible = false
                layoutItems.add([type:"component", id:"agenda", visible:true, row:calRow, col:1, colSpan:2, rowSpan:calRows])
                cfg.homeLayout = layoutItems
            }
        } catch (e) { log.warn "Home agenda tile migration skipped: ${e.message}" }
        cfg.homeAgendaV1 = true
    }
    if (!(cfg.security instanceof Map)) cfg.security = [showHsm:true, showLocks:true, allowUnlock:false, keypadEnabled:false, showContacts:false, showMotion:false]
    try { applyDefaultPlacementControls(cfg) } catch (e) { log.warn "Default controls could not be applied: ${e.message}" }
    cfg.version = appVersion()
    cfg.lastUpdated = now()
    state.dashboardConfig = cfg
    return cfg
}

def getCalendarDeviceCandidates() {
    List candidates = []

    // Use the same device collection that powers Device Inventory and live controls.
    // Hubitat app context does not provide a dependable getAllDevices() discovery path.
    getAuthorizedDevices().each { dev ->
        try {
            List capabilityNames = []
            List attributeNames = []

            capabilityNames = (dev.getCapabilities() ?: []).collect {
                it.name?.toString()
            }.findAll { it }.unique()

            attributeNames = (dev.getSupportedAttributes() ?: []).collect {
                it.name?.toString()
            }.findAll { it }.unique()

            boolean isSwitchDevice = capabilityNames.any {
                it.equalsIgnoreCase("Switch")
            } || attributeNames.any {
                it.equalsIgnoreCase("switch")
            }

            if (isSwitchDevice) {
                String typeName = ""
                String label = ""
                try { typeName = dev.getTypeName()?.toString() ?: "" } catch (ignored) {}
                try {
                    label = dev.label?.toString() ?: dev.displayName?.toString() ?: dev.name?.toString()
                } catch (ignored) {}

                candidates << [
                    id: dev.id?.toString(),
                    label: label ?: "Device ${dev.id}",
                    typeName: typeName,
                    capabilities: capabilityNames,
                    attributes: attributeNames
                ]
            }
        } catch (e) {
            log.warn "Calendar candidate inspection failed for device ${dev?.id}: ${e.message}"
        }
    }

    return candidates.sort { a, b -> a.label.toLowerCase() <=> b.label.toLowerCase() }
}

def apiCalendarDevices() {
    List devices = []
    try {
        devices = getCalendarDeviceCandidates()
    } catch (e) {
        log.error "Calendar device discovery failed: ${e.message}"
    }
    render contentType:"application/json", data:JsonOutput.toJson([devices:devices, count:devices.size()]), status:200
}

def apiCalendarFrame() {
    Map cfg = ensureDashboardConfig()
    String selectedId = cfg.calendarDeviceId?.toString()
    if (!selectedId) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false, error:"No Calendar View 2.0 device is selected in Settings."]), status:200
        return
    }

    def calendarDevice = getAuthorizedDevices().find { it.id?.toString() == selectedId }
    if (!calendarDevice) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false, error:"The selected calendar device is no longer authorized. Check Device Discovery in the app settings."]), status:200
        return
    }

    try {
        def frameValue = calendarDevice.currentValue("myFrame")
        String frameHtml = frameValue?.toString()
        if (!frameHtml?.trim()) {
            render contentType:"application/json", data:JsonOutput.toJson([success:false, error:"Calendar View 2.0 has not published myFrame yet. Open the device and run Refresh."]), status:200
            return
        }
        render contentType:"application/json", data:JsonOutput.toJson([success:true, device:calendarDevice.displayName?.toString(), frame:frameHtml]), status:200
    } catch (e) {
        log.error "Calendar frame read failed for device ${selectedId}: ${e.message}"
        render contentType:"application/json", data:JsonOutput.toJson([success:false, error:"Unable to read the calendar device's myFrame attribute: ${e.message}"]), status:200
    }
}

String hashHomeEditPin(String salt, String pin) {
    byte[] bytes = (salt + ":" + pin).getBytes("UTF-8")
    return java.security.MessageDigest.getInstance("SHA-256").digest(bytes).encodeHex().toString()
}

Map publicDashboardConfig(Map cfg) {
    Map safe = new LinkedHashMap(cfg ?: [:])
    safe.remove("homeEditPinSalt")
    safe.remove("homeEditPinHash")
    safe.homeEditPinConfigured = (state.homeEditPinHash instanceof String && state.homeEditPinHash)
    Map pubSec = safe.security instanceof Map ? new LinkedHashMap(safe.security) : [:]
    pubSec.requireCodeToArm = (settings.keypadRequireCodeToArm == true)
    pubSec.keypadRules = [arm_home:!!keypadRuleIdsFor("keypadRulesArmHome"), arm_away:!!keypadRuleIdsFor("keypadRulesArmAway"), disarm:!!keypadRuleIdsFor("keypadRulesDisarm"), panic:!!keypadRuleIdsFor("keypadRulesPanic")]
    safe.security = pubSec
    safe.screensaver = [
        enabled: (settings.screensaverEnabled == true),
        mode: (settings.screensaverMode ?: "Clock").toString(),
        idleMinutes: ((settings.screensaverIdleMinutes ?: 5) as Integer),
        slideSeconds: ((settings.screensaverSlideSeconds ?: 15) as Integer),
        nightEnabled: (settings.screensaverNightEnabled != false),
        nightStart: ((settings.screensaverNightStart != null ? settings.screensaverNightStart : 22) as Integer),
        nightEnd: ((settings.screensaverNightEnd != null ? settings.screensaverNightEnd : 6) as Integer),
        wake: (settings.screensaverWake != false),
        tapWake: (settings.screensaverTapWake != false),
        fit: ((settings.screensaverFit ?: "").toString().startsWith("Fit") ? "fit" : "fill"),
        hasPhotos: !!(settings.screensaverSources?.toString()?.trim())
    ]
    return safe
}

def apiConfig() {
    Map cfg = ensureDashboardConfig()
    render contentType:"application/json", data:JsonOutput.toJson([config:publicDashboardConfig(cfg)]), status:200
}

boolean isLightingEligibleDevice(dev) {
    try {
        Set capabilityNames = (dev.getCapabilities() ?: []).collect { it.name?.toString()?.toLowerCase() }.findAll { it } as Set
        if (effectiveDeviceKind(dev, (state.dashboardConfig instanceof Map ? state.dashboardConfig : [:])) == "fan") return false
        boolean supportedType = capabilityNames.any { it in ["switch", "outlet", "switchlevel"] }
        boolean hasSwitchState = (dev.getSupportedAttributes() ?: []).any { it.name?.toString()?.equalsIgnoreCase("switch") }
        return supportedType && hasSwitchState
    } catch (ignored) {
        return false
    }
}

def apiConfigSave() {
    String diagnosticAction = "(unparsed)"
    log.info "Home Dashboard apiConfigSave entered. Method=${request?.method}, Content-Type=${request?.contentType}"
    try {

        Map body = [:]
        try { body = request.JSON instanceof Map ? request.JSON : [:] } catch (ignored) {}
        Map cfg = ensureDashboardConfig()
        String action = body.action?.toString()
        diagnosticAction = action ?: "(missing)"
        log.info "Home Dashboard apiConfigSave parsed action=${diagnosticAction}"
        String roomId = body.roomId?.toString()
        Map room = cfg.rooms.find { it.id?.toString() == roomId }
        String error = null

        if (action == "verifyHomeEditPin") {
            String supplied = body.pin?.toString() ?: ""
            boolean valid = false
            boolean enabled = (cfg.homeEditEnabled == true)
            boolean formatOk = (supplied ==~ /\d{4,8}/)
            boolean saltPresent = (state.homeEditPinSalt instanceof String && state.homeEditPinSalt)
            boolean hashPresent = (state.homeEditPinHash instanceof String && state.homeEditPinHash)
            if (enabled && formatOk && saltPresent && hashPresent) {
                String candidate = hashHomeEditPin(state.homeEditPinSalt.toString(), supplied)
                long lockedUntil = (state.homeEditPinLockedUntil ?: 0L) as Long
                if (now() < lockedUntil) valid = false
                else if (candidate == state.homeEditPinHash.toString()) { valid = true; state.homeEditPinFailures = 0; state.homeEditPinLockedUntil = 0L }
                else {
                    int failures = ((state.homeEditPinFailures ?: 0) as Integer) + 1
                    state.homeEditPinFailures = failures
                    if (failures >= 5) { state.homeEditPinLockedUntil = now() + 300000L; state.homeEditPinFailures = 0 }
                }
            }
            String nonce = body.nonce?.toString() ?: ""
            if (!(nonce ==~ /[A-Za-z0-9-]{8,80}/)) {
                log.warn "Home Dashboard PIN verification rejected: invalid request nonce."
                return
            }
            Map authRequests = (state.homeEditAuthRequests instanceof Map) ? new LinkedHashMap(state.homeEditAuthRequests) : [:]
            authRequests[nonce] = [success:valid, error:(valid ? null : "Incorrect PIN or Dashboard Editing is disabled."), expires:(now() + 30000L)]
            if (authRequests.size() > 20) {
                authRequests = authRequests.findAll { key, value -> ((value.expires ?: 0L) as Long) > now() }
            }
            state.homeEditAuthRequests = authRequests
            log.info "Home Dashboard PIN verification completed; valid=${valid}; one-time result stored."
            return
        } else if (action == "saveHomeEditSecurity") {
            error = "Editing access is managed in the Hubitat app settings."
        } else if (action == "saveHomeLayout") {
            Set allowed = ["lighting","audio","climate","security","weather","radar","calendar","agenda","connection","rooms","devices","mode","hsm","quickControls","statusline"] as Set
            List incoming = body.homeLayout instanceof Collection ? body.homeLayout as List : null
            Integer requestedLineCount = 2
            try { requestedLineCount = Math.max(1, Math.min(100, (body.homeLayoutLineCount ?: 2) as Integer)) } catch (ignored) { requestedLineCount = 2 }
            List clean = []
            Set seen = [] as Set
            if (incoming == null || incoming.size() > 30) error = "Invalid Home page layout."
            else {
                incoming.each { item ->
                    if (item instanceof Map && item.type?.toString() == "component") {
                        String id = item.id?.toString()
                        if (allowed.contains(id) && !seen.contains(id)) { seen << id; clean << [type:"component",id:id,visible:(item.visible != false),row:Math.max(1,Math.min(100,(item.row as Integer ?: 1))),col:Math.max(1,Math.min(6,(item.col as Integer ?: 1))),colSpan:Math.max(1,Math.min(6,(item.colSpan as Integer ?: (id=="calendar"?6:(id=="radar"?3:(id=="agenda"?2:1)))))),rowSpan:Math.max(1,Math.min(12,(item.rowSpan as Integer ?: 1)))] }
                        else if (!allowed.contains(id) || seen.contains(id)) error = "The Home page layout contains an invalid or duplicate component."
                    } else if (item instanceof Map && item.type?.toString() == "group") {
                        List members = item.components instanceof Collection ? item.components.collect { it.toString() } : []
                        members = members.findAll { allowed.contains(it) }
                        if (!members || members.size() < 2 || members.unique().size() != members.size() || members.any { seen.contains(it) }) error = "Each group must contain at least two unique Home page components."
                        else {
                            members.each { seen << it }
                            Map visibility = item.visibility instanceof Map ? item.visibility : [:]
                            String groupName = item.name?.toString()?.trim() ?: "Home Group"
                            if (groupName.length() > 50) groupName = groupName.take(50)
                            String groupId = item.id?.toString() ?: "group_${UUID.randomUUID().toString()}"
                            clean << [type:"group",id:groupId,name:groupName,row:Math.max(1,Math.min(100,(item.row as Integer ?: 1))),col:Math.max(1,Math.min(6,(item.col as Integer ?: 1))),colSpan:Math.max(1,Math.min(6,(item.colSpan as Integer ?: 3))),rowSpan:Math.max(1,Math.min(12,(item.rowSpan as Integer ?: 1))),components:members,visibility:members.collectEntries { mid -> [(mid):(visibility[mid] != false)] }]
                        }
                    } else error = "Invalid Home page layout item."
                }
                if (!error && seen.size() != allowed.size()) error = "The Home page layout must include every available component. Hide cards using their visibility checkbox instead of removing them."
                if (!error) { cfg.homeLayout = clean; cfg.homeLayoutLineCount = requestedLineCount }
            }
        } else if (action == "saveRoomLayout") {
            List placedIds = ((cfg.placements[roomId] instanceof Collection) ? cfg.placements[roomId] : []).collect { it.toString() }
            List incomingLayout = body.roomLayout instanceof Collection ? body.roomLayout as List : null
            if (!room) error = "Room not found."
            else if (incomingLayout == null || incomingLayout.size() > 200) error = "Invalid room layout."
            else {
                List cleanLayout = []
                Set seenIds = [] as Set
                incomingLayout.each { item ->
                    if (item instanceof Map) {
                        String layoutId = item.id?.toString()
                        if (layoutId && placedIds.contains(layoutId) && !seenIds.contains(layoutId)) {
                            seenIds << layoutId
                            cleanLayout << [id:layoutId,
                                row:Math.max(1,Math.min(200,(item.row as Integer ?: 1))),
                                col:Math.max(1,Math.min(6,(item.col as Integer ?: 1))),
                                colSpan:Math.max(1,Math.min(6,(item.colSpan as Integer ?: 2))),
                                rowSpan:Math.max(1,Math.min(12,(item.rowSpan as Integer ?: 2)))]
                        }
                    }
                }
                if (!(cfg.roomLayouts instanceof Map)) cfg.roomLayouts = [:]
                cfg.roomLayouts[roomId] = cleanLayout
            }
        } else if (action == "setDeviceType") {
            String typeDeviceId = body.deviceId?.toString()
            String newType = body.type?.toString()
            def typeDevice = getAuthorizedDevices().find { it.id?.toString() == typeDeviceId }
            if (!typeDevice) {
                error = "That device is not currently authorized."
            } else if (!(newType in ["auto", "light", "fan", "switch"])) {
                error = "Invalid device type."
            } else {
                if (!(cfg.deviceTypes instanceof Map)) cfg.deviceTypes = [:]
                if (newType == "auto") {
                    cfg.deviceTypes.remove(typeDeviceId)
                } else {
                    cfg.deviceTypes[typeDeviceId] = newType
                }
                // Refresh the default controls for placements the user has not customized.
                if (cfg.defaultControlKeys instanceof Collection) {
                    cfg.defaultControlKeys.findAll { it.toString().endsWith("::" + typeDeviceId) }.each { k ->
                        cfg.placementControls[k.toString()] = defaultControlsFor(typeDevice, cfg)
                    }
                }
                // A fan cannot stay on the Lighting dashboard.
                if (effectiveDeviceKind(typeDevice, cfg) == "fan" && cfg.lightingDevices instanceof Collection) {
                    cfg.lightingDevices = cfg.lightingDevices.findAll { it.toString() != typeDeviceId }
                }
            }
        } else if (action == "resetPlacementControls") {
            String resetDeviceId = body.deviceId?.toString()
            def resetDevice = getAuthorizedDevices().find { it.id?.toString() == resetDeviceId }
            if (!room) {
                error = "Room not found."
            } else if (!resetDevice) {
                error = "That device is not currently authorized."
            } else {
                List defaults = defaultControlsFor(resetDevice, cfg)
                boolean resetMirror = (cfg.mirrorSettings instanceof Map) && cfg.mirrorSettings[resetDeviceId] == true
                if (resetMirror) {
                    cfg.sharedDeviceControls[resetDeviceId] = defaults
                    (cfg.placements ?: [:]).each { rid, ids ->
                        if (ids instanceof Collection && ids.collect { it.toString() }.contains(resetDeviceId)) {
                            cfg.placementControls[rid.toString() + "::" + resetDeviceId] = defaults.collect { new LinkedHashMap(it) }
                        }
                    }
                } else {
                    cfg.placementControls[roomId + "::" + resetDeviceId] = defaults
                }
                if (!(cfg.defaultControlKeys instanceof Collection)) cfg.defaultControlKeys = []
                String resetKey = roomId + "::" + resetDeviceId
                if (!cfg.defaultControlKeys.contains(resetKey)) cfg.defaultControlKeys << resetKey
            }
        } else if (action == "saveFeatureLayout") {
            String feature = body.feature?.toString()
            List incomingFeatureLayout = body.layout instanceof Collection ? body.layout as List : null
            if (!(feature in ["climate", "security", "favorites"]) || incomingFeatureLayout == null || incomingFeatureLayout.size() > 100) {
                error = "Invalid layout."
            } else {
                List cleanFeatureLayout = []
                Set seenFeatureIds = [] as Set
                incomingFeatureLayout.each { featureItem ->
                    if (!(featureItem instanceof Map)) return
                    String featureItemId = featureItem.id?.toString()
                    if (!featureItemId || seenFeatureIds.contains(featureItemId)) return
                    if (!(featureItemId ==~ '^[A-Za-z0-9_:-]{1,60}$')) return
                    seenFeatureIds << featureItemId
                    cleanFeatureLayout << [id:featureItemId,
                        row:Math.max(1,Math.min(200,(featureItem.row as Integer ?: 1))),
                        col:Math.max(1,Math.min(6,(featureItem.col as Integer ?: 1))),
                        colSpan:Math.max(1,Math.min(6,(featureItem.colSpan as Integer ?: 1))),
                        rowSpan:Math.max(1,Math.min(12,(featureItem.rowSpan as Integer ?: 1)))]
                }
                if (!(cfg.featureLayouts instanceof Map)) cfg.featureLayouts = [:]
                cfg.featureLayouts[feature] = cleanFeatureLayout
            }
        } else if (action == "saveShortcuts") {
            List incomingShortcuts = body.shortcuts instanceof Collection ? body.shortcuts as List : null
            if (incomingShortcuts == null || incomingShortcuts.size() > 40) {
                error = "Invalid shortcuts."
            } else {
                List modeNames = safeModeNames()
                List cleanShortcuts = []
                Set seenShortcutIds = [] as Set
                incomingShortcuts.each { item ->
                    if (!(item instanceof Map)) return
                    String sid = item.id?.toString()?.replaceAll('[^A-Za-z0-9_-]', "")
                    if (sid) sid = sid.take(40)
                    String type = item.type?.toString()
                    String target = item.target?.toString()?.trim()
                    String label = item.name?.toString()?.trim() ?: ""
                    if (!sid || seenShortcutIds.contains(sid) || !(type in ["mode", "rule", "device"]) || !target) return
                    if (type == "device") {
                        if (!(target ==~ /[A-Za-z0-9_-]{1,40}/) || !getAuthorizedDevices().any { it.id?.toString() == target }) return
                        if (!label) label = getAuthorizedDevices().find { it.id?.toString() == target }?.displayName?.toString() ?: ""
                    }
                    if (type == "mode" && !modeNames.contains(target)) return
                    if (type == "rule" && !(target ==~ /\d{1,10}/)) return
                    if (!label) label = (type == "mode") ? target : (type == "device" ? "Device" : "Rule ${target}".toString())
                    seenShortcutIds << sid
                    cleanShortcuts << [id:sid, type:type, name:label.take(40), target:target]
                }
                cfg.shortcuts = cleanShortcuts
            }
        } else if (action == "saveSecurity") {
            Map incomingSec = body.settings instanceof Map ? body.settings as Map : null
            if (incomingSec == null) {
                error = "Invalid security settings."
            } else {
                cfg.security = [
                    showHsm: incomingSec.showHsm != false,
                    showLocks: incomingSec.showLocks != false,
                    allowUnlock: incomingSec.allowUnlock == true,
                    keypadEnabled: (incomingSec.keypadEnabled == true),
                    showContacts: (incomingSec.showContacts == true),
                    showMotion: (incomingSec.showMotion == true)
                ]
            }
        } else if (action == "saveEntertainment") {
            List incomingApps = body.apps instanceof Collection ? body.apps as List : null
            List incomingLayout = body.layout instanceof Collection ? body.layout as List : null
            if (incomingApps == null || incomingLayout == null || incomingApps.size() > 24 || incomingLayout.size() > 100) {
                error = "Invalid entertainment settings."
            } else {
                List cleanApps = []
                incomingApps.each { appItem ->
                    if (!(appItem instanceof Map)) return
                    String appName = appItem.name?.toString()?.trim()
                    String webUrl = appItem.url?.toString()?.trim()
                    String schemeUrl = appItem.appUrl?.toString()?.trim() ?: ""
                    if (!appName || !webUrl) return
                    if (appName.length() > 40) appName = appName.substring(0, 40)
                    if (!(webUrl ==~ '(?i)^https?://\\S{1,500}$')) return
                    if (schemeUrl && (!(schemeUrl ==~ '(?i)^[a-z][a-z0-9+.-]{1,30}:\\S{0,500}$') || (schemeUrl ==~ '(?i)^(javascript|data|vbscript|file|blob|about|http|https):.*'))) schemeUrl = ""
                    String appId = (appItem.id?.toString() ?: ("app_" + cleanApps.size())).replaceAll('[^A-Za-z0-9_-]', "")
                    cleanApps << [id:(appId ? appId.take(40) : ("app_" + cleanApps.size())), name:appName, url:webUrl, appUrl:schemeUrl]
                }
                Set appIds = cleanApps.collect { "app:" + it.id } as Set
                List cleanLayout = []
                Set seenLayout = [] as Set
                incomingLayout.each { layoutItem ->
                    if (!(layoutItem instanceof Map)) return
                    String layoutId = layoutItem.id?.toString()
                    if (!layoutId || seenLayout.contains(layoutId)) return
                    if (!(layoutId ==~ '^(app|zone):[A-Za-z0-9_-]{1,40}$')) return
                    if (layoutId.startsWith("app:") && !appIds.contains(layoutId)) return
                    seenLayout << layoutId
                    cleanLayout << [id:layoutId,
                        row:Math.max(1,Math.min(200,(layoutItem.row as Integer ?: 1))),
                        col:Math.max(1,Math.min(6,(layoutItem.col as Integer ?: 1))),
                        colSpan:Math.max(1,Math.min(6,(layoutItem.colSpan as Integer ?: 1))),
                        rowSpan:Math.max(1,Math.min(12,(layoutItem.rowSpan as Integer ?: 1)))]
                }
                cfg.entertainmentApps = cleanApps
                cfg.entertainmentLayout = cleanLayout
            }
        } else if (action == "saveCalendarDevice") {
            log.info "Calendar device save request received. Selected device ID: ${body.deviceId ?: '(none)'}"
            String selectedId = body.deviceId?.toString()
            if (selectedId) {
                Map selectedDevice = null
                try {
                    selectedDevice = getCalendarDeviceCandidates().find { it.id?.toString() == selectedId }
                } catch (ignored) {}
                if (!selectedDevice) error = "Selected device was not found among the dashboard's authorized switch devices. Check Device Discovery and authorize it under Switch Devices."
                else {
                    cfg.calendarDeviceId = selectedId
                    log.info "Calendar device ${selectedId} saved to dashboard configuration."
                }
            } else {
                cfg.remove("calendarDeviceId")
                log.info "Calendar device selection cleared."
            }
        } else if (action == "toggleLightingDevice") {
            String deviceId = body.deviceId?.toString()
            def device = getAuthorizedDevices().find { it.id?.toString() == deviceId }
            if (!device) error = "That device is not currently authorized."
            else {
                if (!(cfg.lightingDevices instanceof Collection)) cfg.lightingDevices = []
                List lighting = cfg.lightingDevices.collect { it.toString() }
                if (lighting.contains(deviceId)) lighting.removeAll { it == deviceId }
                else if (!isLightingEligibleDevice(device)) error = "Only Switch, Outlet, and SwitchLevel devices with a switch state can be added to the Lighting Dashboard."
                else lighting << deviceId
                if (!error) cfg.lightingDevices = lighting
            }
        } else if (action == "toggleFavorite") {
            String deviceId = body.deviceId?.toString()
            def device = getAuthorizedDevices().find { it.id?.toString() == deviceId }
            if (!device) error = "That device is not currently authorized."
            else {
                if (!(cfg.favorites instanceof Collection)) cfg.favorites = []
                List favorites = cfg.favorites.collect { it.toString() }
                if (favorites.contains(deviceId)) favorites.removeAll { it == deviceId }
                else favorites << deviceId
                cfg.favorites = favorites
            }
        } else if (action == "createRoom") {
            String name = body.name?.toString()?.trim()
            if (!name) error = "Room name is required."
            else if (name.length() > 50) error = "Room names must be 50 characters or fewer."
            else {
                String id = "custom_${UUID.randomUUID().toString()}"
                cfg.rooms << [id:id, name:name, source:"dashboard", hidden:false, order:cfg.rooms.size()]
                cfg.placements[id] = []
            }
        } else if (action == "renameRoom") {
            String name = body.name?.toString()?.trim()
            if (!room) error = "Room not found."
            else if (!name) error = "Room name is required."
            else if (name.length() > 50) error = "Room names must be 50 characters or fewer."
            else room.name = name
        } else if (action == "setRoomHidden") {
            if (!room) error = "Room not found."
            else room.hidden = (body.hidden == true)
        } else if (action == "setRoomShowEmpty") {
            if (!room) error = "Room not found."
            else {
                room.showEmpty = (body.show == true)
                if (room.showEmpty) room.hidden = false
            }
        } else if (action == "moveRoom") {
            if (!room) error = "Room not found."
            else {
                List ordered = cfg.rooms.sort { (it.order ?: 0) }
                int index = ordered.findIndexOf { it.id?.toString() == roomId }
                int target = body.direction == "up" ? index - 1 : index + 1
                if (index >= 0 && target >= 0 && target < ordered.size()) {
                    def swap = ordered[index].order; ordered[index].order = ordered[target].order; ordered[target].order = swap
                }
            }
        } else if (action == "savePlacementControls") {
            String deviceId = body.deviceId?.toString()
            def device = getAuthorizedDevices().find { it.id.toString() == deviceId }
            if (!room) error = "Room not found."
            else if (!device) error = "That device is not currently authorized."
            else {
                Map commandInfo = getDeviceCommandMetadata(device)
                Set validNames = (commandInfo.commands ?: []).collect { it.name?.toString() } as Set
                List incoming = body.controls instanceof Collection ? body.controls as List : []
                List clean = []
                incoming.each { item ->
                    if (item instanceof Map) {
                        String commandName = item.command?.toString()
                        if (commandName && validNames.contains(commandName)) {
                            String label = item.label?.toString()?.trim()
                            if (!label) label = commandName
                            if (label.length() > 60) label = label.take(60)
                            clean << [command:commandName, label:label, visible:(item.visible == true), order:(item.order instanceof Number ? item.order.intValue() : clean.size())]
                        }
                    }
                }
                if (!(cfg.placementControls instanceof Map)) cfg.placementControls = [:]
                if (!(cfg.mirrorSettings instanceof Map)) cfg.mirrorSettings = [:]
                if (!(cfg.sharedDeviceControls instanceof Map)) cfg.sharedDeviceControls = [:]
                boolean mirror = (body.mirror == true)
                cfg.mirrorSettings[deviceId] = mirror
                if (!(cfg.defaultControlKeys instanceof Collection)) cfg.defaultControlKeys = []
                cfg.defaultControlKeys = cfg.defaultControlKeys.findAll { k -> mirror ? !k.toString().endsWith("::" + deviceId) : (k.toString() != (roomId + "::" + deviceId)) }
                clean = clean.sort { a,b -> (a.order ?: 0) <=> (b.order ?: 0) }
                if (mirror) {
                    cfg.sharedDeviceControls[deviceId] = clean
                    (cfg.placements ?: [:]).each { rid, ids ->
                        if (ids instanceof Collection && ids.collect { it.toString() }.contains(deviceId)) {
                            cfg.placementControls["${rid}::${deviceId}"] = clean.collect { new LinkedHashMap(it) }
                        }
                    }
                } else {
                    cfg.placementControls["${roomId}::${deviceId}"] = clean
                    cfg.sharedDeviceControls.remove(deviceId)
                }
            }
        } else if (action == "addPlacement" || action == "removePlacement") {
            String deviceId = body.deviceId?.toString()
            if (!room) error = "Room not found."
            else if (!getAuthorizedDevices().any { it.id.toString() == deviceId }) error = "That device is not currently authorized in Device Discovery."
            else {
                List ids = (cfg.placements[roomId] instanceof Collection) ? cfg.placements[roomId].collect { it.toString() } : []
                if (action == "addPlacement" && !ids.contains(deviceId)) ids << deviceId
                if (action == "removePlacement") {
                    ids.removeAll { it == deviceId }
                    if (cfg.placementControls instanceof Map) cfg.placementControls.remove("${roomId}::${deviceId}")
                    if (cfg.roomLayouts instanceof Map && cfg.roomLayouts[roomId] instanceof List) cfg.roomLayouts[roomId] = cfg.roomLayouts[roomId].findAll { it.id?.toString() != deviceId }
                }
                cfg.placements[roomId] = ids
            }
        } else {
            error = "Unknown dashboard configuration action."
        }

        if (error) {
            render contentType:"application/json", data:JsonOutput.toJson([success:false,error:error]), status:400
            return
        }
        cfg.lastUpdated = now()
        state.dashboardConfig = cfg
        render contentType:"application/json", data:JsonOutput.toJson([success:true,config:publicDashboardConfig(cfg),message:(action == "saveHomeEditSecurity" ? "Editing access settings saved." : null)]), status:200

    } catch (e) {
        log.error "Home Dashboard apiConfigSave failed. Action=${diagnosticAction}; ${e.class?.name}: ${e.message}"
        try {
            render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Dashboard configuration request failed. Check Hubitat Logs for the diagnostic details."]), status:500
        } catch (renderError) {
            log.error "Home Dashboard apiConfigSave could not render its error response: ${renderError.class?.name}: ${renderError.message}"
        }
        return
    }
}

/* =================================================
   COMMAND EXECUTION API
================================================= */

def apiLightingBulk() {
    Map body = [:]
    try { body = request.JSON instanceof Map ? request.JSON : [:] } catch (ignored) {}
    String roomId = body.roomId?.toString()
    String commandName = body.command?.toString()
    if (!(commandName in ["on","off"])) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Only All On and All Off are supported."]), status:400
        return
    }
    Map cfg = ensureDashboardConfig()
    def room = cfg.rooms.find { it.id?.toString() == roomId }
    if (!room) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Dashboard room not found."]), status:404
        return
    }
    Set designated = (cfg.lightingDevices instanceof Collection ? cfg.lightingDevices : []).collect { it.toString() } as Set
    List placed = (cfg.placements[roomId] instanceof Collection ? cfg.placements[roomId] : []).collect { it.toString() }
    List eligible = []
    getAuthorizedDevices().each { dev ->
        String id = dev.id?.toString()
        if (designated.contains(id) && placed.contains(id)) {
            boolean hasCommand = false
            boolean lightingType = isLightingEligibleDevice(dev)
            try { hasCommand = (getDeviceCommandMetadata(dev).commands ?: []).any { c -> c.name?.toString()?.equalsIgnoreCase(commandName) } } catch (ignored) {}
            if (lightingType && hasCommand) eligible << dev
        }
    }
    int succeeded = 0
    List failed = []
    eligible.each { dev ->
        try { dev."${commandName}"(); succeeded++ }
        catch (e) { failed << [device:dev.displayName?.toString() ?: dev.id.toString(),error:e.message ?: "Command failed"] }
    }
    log.info "Lighting bulk ${commandName} for room ${room.name}: ${succeeded}/${eligible.size()} succeeded."
    render contentType:"application/json", data:JsonOutput.toJson([success:failed.isEmpty(),sent:succeeded,total:eligible.size(),failed:failed]), status:(failed.isEmpty()?200:207)
}

Map keypadRuleOptionsMap() {
    Map opts = [:]
    ["5.0", "4.1", "4.0"].each { String ver ->
        if (opts) return
        try {
            def list = RMUtils.getRuleList(ver)
            (list ?: []).each { entry ->
                if (entry instanceof Map) { entry.each { k, v -> opts[k.toString()] = v.toString() } }
            }
        } catch (e) {
            log.warn "Rule Machine rule list (${ver}) unavailable: ${e.message}"
        }
    }
    return opts
}

List keypadRuleIdsFor(String settingName) {
    List ids = ((settings[settingName] ?: []) as List).collect { it.toString() }
    String textName = settingName.replace("keypadRules", "keypadRuleIds")
    String typed = settings[textName]?.toString() ?: ""
    typed.split(",").each { String part ->
        String t = part.trim()
        if (t ==~ /\d{1,10}/ && !ids.contains(t)) ids << t
    }
    return ids
}

boolean keypadCodeIsValid(String code, Map matched) {
    boolean found = false
    matched.locks = 0
    matched.codes = 0
    matched.unreadable = 0
    (((settings.keypadCodeLocks ?: []) as List) + ((settings.keypadCodePads ?: []) as List)).each { lockDev ->
        try {
            matched.locks = (matched.locks as Integer) + 1
            def raw = lockDev.currentValue("lockCodes")
            if (!raw) { log.warn "Keypad: ${lockDev} has no lockCodes value."; return }
            String text = raw.toString()
            if (!text.startsWith("{")) { try { text = decrypt(text) } catch (ignored) {} }
            if (!text.startsWith("{")) { matched.unreadable = (matched.unreadable as Integer) + 1; log.warn "Keypad: ${lockDev} lock codes are encrypted and could not be read."; return }
            def parsed = new JsonSlurper().parseText(text)
            if (!(parsed instanceof Map)) return
            parsed.each { slot, info ->
                if (!(info instanceof Map)) return
                String stored = info.code?.toString()
                if (!stored) return
                matched.codes = (matched.codes as Integer) + 1
                if (!(stored ==~ /\d{3,12}/)) { try { stored = decrypt(stored) } catch (ignored) {} }
                if (stored == code) { found = true; matched.name = info.name?.toString() }
            }
        } catch (e) {
            log.warn "Keypad could not read lock codes from ${lockDev}: ${e.message}"
        }
    }
    return found
}

void runKeypadRules(List ruleIds) {
    try {
        RMUtils.sendAction(ruleIds, "runRuleAct", app.label, "5.0")
    } catch (e) {
        RMUtils.sendAction(ruleIds, "runRuleAct", app.label)
    }
}

List safeModeNames() {
    try { return (location.modes ?: []).collect { it.name?.toString() }.findAll { it } } catch (ignored) { return [] }
}

def apiRules() {
    List rules = []
    try {
        keypadRuleOptionsMap().each { k, v -> rules << [id:k.toString(), name:v.toString()] }
        rules = rules.sort { it.name.toLowerCase() }
    } catch (e) {
        log.warn "Dashboard could not list rules: ${e.message}"
    }
    render contentType:"application/json", data:JsonOutput.toJson([rules:rules]), status:200
}

def apiShortcut() {
    Map body = [:]
    try { body = request.JSON instanceof Map ? request.JSON : [:] } catch (ignored) {}
    String id = body.id?.toString()
    Map cfg = ensureDashboardConfig()
    Map sc = ((cfg.shortcuts ?: []) as List).find { it instanceof Map && it.id?.toString() == id }
    if (!sc) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"That favorite no longer exists."]), status:404
        return
    }
    try {
        String label = sc.name?.toString() ?: "shortcut"
        if (sc.type == "mode") {
            String modeName = sc.target?.toString()
            if (!safeModeNames().contains(modeName)) {
                render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"That mode no longer exists in Hubitat."]), status:400
                return
            }
            location.setMode(modeName)
            log.info "Dashboard favorite '${label}': mode set to ${modeName}."
        } else if (sc.type == "rule") {
            runKeypadRules([sc.target.toString()])
            log.info "Dashboard favorite '${label}': ran rule ${sc.target}."
        } else {
            render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Unknown favorite type."]), status:400
            return
        }
        render contentType:"application/json", data:JsonOutput.toJson([success:true,message:"Done."]), status:200
    } catch (e) {
        log.warn "Dashboard favorite failed: ${e.message}"
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:("Could not run it: " + (e.message ?: e.toString())).toString()]), status:500
    }
}

List scrapeSharedAlbum(String url) {
    List urls = []
    try {
        httpGet([uri: url, timeout: 25, textParser: true, followRedirects: true]) { resp ->
            String body = resp.data?.text ?: ""
            def matcher = (body =~ /https:\/\/lh3\.googleusercontent\.com\/pw\/[A-Za-z0-9_\-]+/)
            while (matcher.find()) { urls << matcher.group() }
        }
    } catch (e) {
        log.warn "Screensaver could not read the shared album: ${e.message}"
    }
    return urls.unique()
}

List screensaverPhotoList() {
    String raw = settings.screensaverSources?.toString() ?: ""
    if (!raw.trim()) return []
    Map cache = state.photoCache instanceof Map ? state.photoCache : [:]
    if (cache.raw == raw && cache.urls instanceof List && cache.urls && (now() - ((cache.at ?: 0L) as Long)) < 21600000L) return cache.urls as List
    List out = []
    raw.split(/\r?\n/).each { String line ->
        String u = line.trim()
        if (!(u ==~ /(?i)^https?:\/\/\S+$/)) return
        if (u ==~ /(?i)^https?:\/\/(photos\.app\.goo\.gl|photos\.google\.com)\/.*/) out.addAll(scrapeSharedAlbum(u))
        else out << u
    }
    out = out.unique().take(200)
    state.photoCache = [raw: raw, at: now(), urls: out]
    log.info "Screensaver: ${out.size()} photo(s) available."
    return out
}

def apiPhotos() {
    List photos = []
    try { photos = screensaverPhotoList() } catch (e) { log.warn "Screensaver photo list failed: ${e.message}" }
    render contentType:"application/json", data:JsonOutput.toJson([photos:photos]), status:200
}

def apiKeypad() {
    try {
        apiKeypadHandle()
    } catch (e) {
        log.error "Dashboard keypad failed unexpectedly: ${e.message}"
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:("Keypad error: " + (e.message ?: e.toString())).toString()]), status:500
    }
}

def apiKeypadHandle() {
    Map body = [:]
    try { body = request.JSON instanceof Map ? request.JSON : [:] } catch (ignored) {}
    Map cfg = ensureDashboardConfig()
    Map sec = cfg.security instanceof Map ? cfg.security : [:]
    Map buttons = [
        arm_home:[setting:"keypadRulesArmHome", label:"Arm Home"],
        arm_away:[setting:"keypadRulesArmAway", label:"Arm Away"],
        disarm:[setting:"keypadRulesDisarm", label:"Disarm"],
        panic:[setting:"keypadRulesPanic", label:"Panic"]
    ]
    String button = body.button?.toString()
    Map meta = buttons[button]
    if (sec.keypadEnabled != true) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"The keypad is not enabled."]), status:403
        return
    }
    if (!meta) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Unknown keypad button."]), status:400
        return
    }
    boolean needsCode = (button == "disarm") || (button != "panic" && settings.keypadRequireCodeToArm == true)
    String who = ""
    log.info "Dashboard keypad: ${meta.label} pressed${needsCode ? ' (code required)' : ''}."
    if (needsCode) {
        long lockedUntil = ((state.keypadLockedUntil ?: 0L) as Long)
        if (now() < lockedUntil) {
            long secs = Math.max(1L, (long)Math.ceil((lockedUntil - now()) / 1000.0d))
            render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Too many invalid codes. Try again in ${secs} seconds.".toString()]), status:429
            return
        }
        String code = body.code?.toString()?.trim() ?: ""
        Map matched = [:]
        if (!settings.keypadCodeLocks && !settings.keypadCodePads) {
            log.warn "Dashboard keypad: ${meta.label} refused because no locks or keypads are selected for code verification in the app settings (locks: ${((settings.keypadCodeLocks ?: []) as List).size()}, keypads: ${((settings.keypadCodePads ?: []) as List).size()})."
            render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"No locks or keypads are selected for code verification. Choose them in the app settings."]), status:400
            return
        }
        if (!(code ==~ /\d{3,12}/) || !keypadCodeIsValid(code, matched)) {
            int fails = ((state.keypadFailures ?: 0) as Integer) + 1
            if (fails >= 5) {
                state.keypadLockedUntil = now() + 300000L
                fails = 0
                log.warn "Dashboard keypad locked for 5 minutes after repeated invalid codes."
            }
            state.keypadFailures = fails
            log.warn "Dashboard keypad: invalid code entered for ${meta.label}. Checked ${matched.locks ?: 0} lock(s), found ${matched.codes ?: 0} stored code(s), ${matched.unreadable ?: 0} unreadable."
            render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Invalid code."]), status:403
            return
        }
        state.keypadFailures = 0
        who = matched.name ?: ""
        log.info "Dashboard keypad: valid code${who ? ' for ' + who : ''}."
    }
    List ruleIds = keypadRuleIdsFor(meta.setting.toString())
    if (!ruleIds) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"No rule is assigned to ${meta.label}. Choose one in the app settings.".toString()]), status:400
        return
    }
    try {
        runKeypadRules(ruleIds)
        log.info "Dashboard keypad: ${meta.label}${who ? ' by ' + who : ''} ran ${ruleIds.size()} rule(s)."
        render contentType:"application/json", data:JsonOutput.toJson([success:true,message:"${meta.label} sent.".toString()]), status:200
    } catch (e) {
        log.warn "Dashboard keypad could not run rules for ${meta.label}: ${e.message}"
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Rule Machine could not run the rule: ${e.message}".toString()]), status:500
    }
}

def apiCommand() {
    Map body = [:]
    try { body = request.JSON instanceof Map ? request.JSON : [:] } catch (ignored) {}
    String deviceId = body.deviceId?.toString()
    String roomId = body.roomId?.toString()
    String commandName = body.command?.toString()
    Map cfg = ensureDashboardConfig()
    def room = cfg.rooms.find { it.id?.toString() == roomId }
    def device = getAuthorizedDevices().find { it.id?.toString() == deviceId }
    if (!device) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Device is not currently authorized."]), status:403
        return
    }
    boolean securityRoute = (roomId == "__security__")
    if (!securityRoute && (!room || !((cfg.placements[roomId] ?: []).collect { it.toString() }.contains(deviceId)))) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Device is not placed in that Dashboard room."]), status:403
        return
    }
    if (!commandName || !(body.arguments instanceof Collection)) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"A command and argument list are required."]), status:400
        return
    }
    List configured = (cfg.mirrorSettings[deviceId] == true) ? (cfg.sharedDeviceControls[deviceId] ?: []) : (cfg.placementControls["${roomId}::${deviceId}"] ?: [])
    boolean commandAllowed
    if (securityRoute) {
        Map sec = cfg.security instanceof Map ? cfg.security : [:]
        boolean isLock = false
        try { isLock = device.hasCapability("Lock") } catch (ignored) {}
        commandAllowed = (isLock && (commandName == "lock" || (commandName == "unlock" && sec.allowUnlock == true)))
    } else {
        commandAllowed = configured.any { it.command?.toString() == commandName && it.visible == true }
    }
    if (securityRoute && commandAllowed) log.info "Dashboard security page: ${commandName} sent to ${device}."
    if (!commandAllowed) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"That command is not enabled for this Dashboard placement."]), status:403
        return
    }
    Map info = getDeviceCommandMetadata(device)
    int sentArgCount = (body.arguments as List).size()
    List sameName = (info.commands ?: []).findAll { it.name?.toString() == commandName }
    // Drivers may define overloads (for example fanOn() and fanOn(duration)); use the one matching the argument count.
    def commandMeta = sameName.find { ((it.parameters ?: []) as List).size() == sentArgCount } ?: sameName.sort { ((it.parameters ?: []) as List).size() }.find { true }
    if (!commandMeta) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"That command is not supported by this device."]), status:400
        return
    }
    List params = commandMeta.parameters ?: []
    List rawArgs = body.arguments as List
    if (rawArgs.size() != params.size()) {
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:"Incorrect number of command parameters."]), status:400
        return
    }
    List args = []
    try {
        params.eachWithIndex { param, index ->
            String value = rawArgs[index] == null ? "" : rawArgs[index].toString()
            if (param.required == true && !value.trim()) throw new IllegalArgumentException("${param.name ?: 'A parameter'} is required.")
            String type = param.type?.toString()?.toLowerCase() ?: ""
            // Hubitat dimmer drivers commonly expose setLevel(level, duration).
            // An empty optional duration must be sent as zero, not null; some drivers
            // cast the duration argument and throw ClassCastException when it is null.
            if ((commandName == "setLevel" && index == 0) || (commandName == "setVolume" && index == 0)) {
                if (!value.trim()) throw new IllegalArgumentException("${param.name ?: 'Value'} is required.")
                args << Integer.valueOf(value.trim())
            }
            else if ((commandName == "setLevel" && index == 1) && !value.trim()) {
                args << 0
            }
            else if ((commandName in ["setHeatingSetpoint", "setCoolingSetpoint", "setThermostatSetpoint"]) && index == 0) {
                if (!value.trim()) throw new IllegalArgumentException("${param.name ?: 'Temperature'} is required.")
                args << new BigDecimal(value.trim())
            }
            else if (type.contains("integer") || type == "int") args << (value.trim() ? Integer.valueOf(value.trim()) : null)
            else if (type.contains("long")) args << (value.trim() ? Long.valueOf(value.trim()) : null)
            else if (type.contains("double") || type.contains("float") || type.contains("decimal")) args << (value.trim() ? Double.valueOf(value.trim()) : null)
            else if (type.contains("boolean")) {
                if (value.trim() && !(value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false"))) throw new IllegalArgumentException("${param.name ?: 'Boolean parameter'} must be true or false.")
                args << (value.trim() ? Boolean.valueOf(value.trim()) : null)
            } else args << value
        }
        device."${commandName}"(*args)
        render contentType:"application/json", data:JsonOutput.toJson([success:true,message:"Command sent."]), status:200
    } catch (e) {
        log.warn "Dashboard command failed for device ${deviceId}, command ${commandName}: ${e.message}"
        render contentType:"application/json", data:JsonOutput.toJson([success:false,error:(e.message ?: "Hubitat could not execute that command.")]), status:400
    }
}

/* =================================================
   ONE-TIME HOME EDIT AUTHORIZATION RESULT
================================================= */

def apiEditAuth() {
    String nonce = params.nonce?.toString() ?: ""
    Map authRequests = (state.homeEditAuthRequests instanceof Map) ? new LinkedHashMap(state.homeEditAuthRequests) : [:]
    Map result = authRequests[nonce] instanceof Map ? new LinkedHashMap(authRequests[nonce]) : null
    if (result) {
        authRequests.remove(nonce)
        state.homeEditAuthRequests = authRequests
    }
    boolean available = (result != null && ((result.expires ?: 0L) as Long) >= now())
    render contentType:"application/json",
           data:JsonOutput.toJson(available ? [success:(result.success == true), error:result.error] : [success:false, error:"PIN verification result was unavailable or expired. Please try again."]),
           status:200
}

/* =================================================
   STATUS API
================================================= */

String safeTempScale() {
    try { return location.temperatureScale?.toString() ?: "F" } catch (ignored) { return "F" }
}

String safeHsmStatus() {
    try { return location.hsmStatus?.toString() ?: "" } catch (ignored) { return "" }
}

def apiStatus() {
    List rooms = []

    try {
        rooms = (getRooms() ?: []).collect { room ->
            [
                id: room.id?.toString(),
                name: room.name?.toString() ?: "Unnamed Room"
            ]
        }.sort { it.name?.toLowerCase() }
    } catch (e) {
        log.error "Room discovery failed: ${e.message}"
    }

    Map result = [
        application: "Home Dashboard Core",
        version: appVersion(),
        homeName: (settings.homeName?.toString()?.trim() ?: "Home"),
        platformVersion: getPlatformVersion(),
        hubName: location.name?.toString() ?: "Hubitat",
        mode: location.mode?.toString() ?: "",
        modes: safeModeNames(),
        hsmStatus: safeHsmStatus(),
        tempScale: safeTempScale(),
        latitude: location.latitude,
        longitude: location.longitude,
        rooms: rooms,
        timestamp: now()
    ]

    render contentType: "application/json",
           data: JsonOutput.toJson(result),
           status: 200
}

/* =================================================
   DEVICE COMMAND DISCOVERY
================================================= */

/*
 * Read-only discovery. This does not invoke commands or alter devices.
 * getSupportedCommands() is documented by Hubitat. Command parameter
 * metadata is exposed by the platform Command object; access is guarded
 * because custom/older drivers may provide incomplete metadata.
 */
def getDeviceCommandMetadata(dev) {
    List result = []
    String discoveryError = null
    String discoveryNote = null

    try {
        def supported = dev.getSupportedCommands()
        (supported ?: []).each { command ->
            try {
                String commandName = null
                try { commandName = command.name?.toString() } catch (ignored) {}
                if (!commandName) {
                    try { commandName = command.getName()?.toString() } catch (ignored) {}
                }
                if (!commandName) commandName = command.toString()

                List parameters = []
                try {
                    def rawParameters = command.getParameters()
                    (rawParameters ?: []).eachWithIndex { parameter, index ->
                        Map p = [:]
                        if (parameter instanceof Map) {
                            p.name = parameter.name?.toString() ?: "Parameter ${index + 1}"
                            p.type = parameter.type?.toString() ?: "Unspecified"
                            p.description = parameter.description?.toString()
                            p.required = (parameter.required == true) || (p.name.endsWith("*"))
                            def constraints = parameter.constraints
                            if (constraints instanceof Collection) {
                                p.constraints = constraints.collect { it?.toString() }.findAll { it }
                            }
                        } else {
                            p.name = "Parameter ${index + 1}"
                            p.type = parameter?.toString() ?: "Unspecified"
                            p.required = false
                        }
                        parameters << p
                    }
                } catch (parameterError) {
                    discoveryNote = "Some parameter details could not be read for every command."
                }

                result << [name:commandName, parameters:parameters]
            } catch (commandError) {
                log.warn "Command metadata error for device ${dev.id}: ${commandError.message}"
            }
        }
    } catch (e) {
        discoveryError = "Command discovery unavailable: ${e.message ?: e.toString()}"
        log.warn "Command discovery failed for device ${dev.id}: ${e.message}"
    }

    result.sort { a, b -> a.name.toLowerCase() <=> b.name.toLowerCase() }
    return [commands:result, error:discoveryError, note:discoveryNote]
}

/* =================================================
   LIGHTWEIGHT DEVICE STATE API
================================================= */

def apiDeviceStates() {
    List devices = []
    getAuthorizedDevices().each { dev ->
        try {
            Map currentStates = [:]
            (dev.getSupportedAttributes() ?: []).each { attr ->
                String attributeName = attr.name?.toString()
                if (attributeName) {
                    try {
                        def value = dev.currentValue(attributeName)
                        if (value != null) currentStates[attributeName] = value.toString()
                    } catch (ignored) {}
                }
            }
            devices << [id: dev.id?.toString(), states: currentStates]
        } catch (e) {
            log.debug "Device state refresh skipped for ${dev.id}: ${e.message}"
        }
    }
    render contentType: "application/json",
           data: JsonOutput.toJson([devices: devices, timestamp: now()]),
           status: 200
}

/* =================================================
   DEVICE INVENTORY API
================================================= */

def apiDevices() {
    List devices = []

    getAuthorizedDevices().each { dev ->
        try {
            List capabilities = []
            List attributes = []
            Map currentStates = [:]

            capabilities = (dev.getCapabilities() ?: []).collect {
                it.name?.toString()
            }.findAll { it }.unique().sort()

            attributes = (dev.getSupportedAttributes() ?: []).collect {
                it.name?.toString()
            }.findAll { it }.unique().sort()

            attributes.each { attributeName ->
                try {
                    def value = dev.currentValue(attributeName)
                    if (value != null) {
                        currentStates[attributeName] = value.toString()
                    }
                } catch (ignored) {}
            }

            Map commandInfo = getDeviceCommandMetadata(dev)

            devices << [
                id: dev.id?.toString(),
                name: dev.displayName?.toString()
                    ?: dev.name?.toString()
                    ?: "Unnamed Device",
                room: dev.getRoomName()?.toString() ?: "Unassigned",
                manufacturer: dev.getDataValue("manufacturer"),
                model: dev.getDataValue("model"),
                driver: dev.getTypeName()?.toString() ?: "Unknown",
                capabilities: capabilities,
                attributes: attributes,
                states: currentStates,
                commands: commandInfo.commands,
                commandDiscoveryError: commandInfo.error,
                commandDiscoveryNote: commandInfo.note
            ]

        } catch (e) {
            log.warn "Device inventory error for ${dev.id}: ${e.message}"
        }
    }

    devices.sort { a,b ->
        a.name.toLowerCase() <=> b.name.toLowerCase()
    }

    Map result = [
        count: devices.size(),
        devices: devices,
        timestamp: now()
    ]

    render contentType: "application/json",
           data: JsonOutput.toJson(result),
           status: 200
}
