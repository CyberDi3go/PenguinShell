// SPDX-License-Identifier: GPL-3.0-or-later
// First values for Firefox in this Debian. All of them can be changed in
// about:config, and the choices of the user are kept in the profile.

// Android closes the programs of an app beyond a small number. Fewer helpers
// keep both Firefox and the desktop alive, and take less memory.
pref("fission.autostart", false);
pref("dom.ipc.processCount", 3);
pref("dom.ipc.processPrelaunch.enabled", false);
pref("dom.ipc.forkserver.enable", false);
pref("browser.tabs.remote.separatePrivilegedContentProcess", false);
pref("browser.tabs.remote.separatePrivilegedMozillaWebContentProcess", false);
pref("network.process.enabled", false);
pref("media.utility-process.enabled", false);
pref("media.allow-audio-non-utility", true);
pref("browser.tabs.unloadOnLowMemory", true);

// The processor draws. These codecs cost it the least.
pref("gfx.webrender.software", true);
pref("media.hardware-video-decoding.enabled", false);
pref("media.av1.enabled", false);

// Private by default.
pref("datareporting.policy.dataSubmissionEnabled", false);
pref("datareporting.policy.firstRunURL", "");
pref("datareporting.healthreport.uploadEnabled", false);
pref("datareporting.usage.uploadEnabled", false);
pref("toolkit.telemetry.unified", false);
pref("app.normandy.enabled", false);
pref("app.shield.optoutstudies.enabled", false);
pref("privacy.trackingprotection.enabled", true);
pref("privacy.trackingprotection.socialtracking.enabled", true);
pref("privacy.globalprivacycontrol.enabled", true);
pref("browser.newtabpage.activity-stream.feeds.telemetry", false);
pref("browser.newtabpage.activity-stream.telemetry", false);
pref("browser.newtabpage.activity-stream.showSponsored", false);
pref("browser.newtabpage.activity-stream.showSponsoredTopSites", false);
pref("browser.newtabpage.activity-stream.feeds.section.topstories", false);
pref("browser.topsites.contile.enabled", false);
pref("browser.urlbar.suggest.quicksuggest.sponsored", false);
pref("browser.urlbar.suggest.quicksuggest.nonsponsored", false);

// Straight to the page, in Spanish and without questions.
pref("intl.locale.requested", "es-ES");
pref("browser.aboutwelcome.enabled", false);
pref("browser.startup.homepage_override.mstone", "ignore");
pref("browser.shell.checkDefaultBrowser", false);
