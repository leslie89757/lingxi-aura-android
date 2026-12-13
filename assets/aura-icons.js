/**
 * Aura Design System v3.1 — Razor-Sharp Vector Icon Library
 * 24x24 optical grid · stroke 1.85 · Obsidian Titanium Glass aesthetic
 */
(function (global) {
  "use strict";

  var AuraIcons = {
    sparkle:
      '<path d="M10.2 2.8l1.85 5.15L17.2 9.8l-5.15 1.85L10.2 16.8l-1.85-5.15L3.2 9.8l5.15-1.85L10.2 2.8z"/>' +
      '<path d="M18.8 14.8l.95 2.25 2.25.95-2.25.95-.95 2.25-.95-2.25-2.25-.95 2.25-.95.95-2.25z"/>',

    focus:
      '<circle cx="12" cy="12" r="7.8"/>' +
      '<circle cx="12" cy="12" r="2.8"/>' +
      '<path d="M12 2.2v2.2M12 19.6v2.2M2.2 12h2.2M19.6 12h2.2"/>',

    folderNas:
      '<path d="M3 7.2A2.2 2.2 0 0 1 5.2 5h3.9l2 2.1h7.7A2.2 2.2 0 0 1 21 9.3v8.5a2.2 2.2 0 0 1-2.2 2.2H5.2A2.2 2.2 0 0 1 3 17.8V7.2z"/>' +
      '<path d="M6.8 14.5h10.4"/>' +
      '<circle cx="8.5" cy="14.5" r="0.8" fill="currentColor" stroke="none"/>' +
      '<circle cx="11.2" cy="14.5" r="0.8" fill="currentColor" stroke="none"/>',

    shieldVault:
      '<path d="M12 2.6l7.2 3.1v5.7c0 4.95-3.05 9.25-7.2 10.7-4.15-1.45-7.2-5.75-7.2-10.7V5.7L12 2.6z"/>' +
      '<circle cx="12" cy="10.6" r="1.7"/>' +
      '<path d="M12 12.3v3.1"/>',

    chatOrb:
      '<path d="M20.8 11.6a8.6 8.6 0 0 1-8.6 8.6 8.8 8.8 0 0 1-3.85-.88L3.2 20.6l1.38-5.12a8.6 8.6 0 1 1 16.22-3.88z"/>' +
      '<path d="M12.1 7.8l.95 2.25 2.25.95-2.25.95-.95 2.25-.95-2.25-2.25-.95 2.25-.95.95-2.25z"/>',

    wechat:
      '<path d="M9.4 4.2C5.3 4.2 2 6.9 2 10.3c0 1.9 1.05 3.58 2.68 4.72L4 17.5l2.7-1.35c.86.26 1.78.4 2.74.4.32 0 .64-.02.95-.05a5.3 5.3 0 0 1-.44-2.1c0-3.12 2.98-5.65 6.65-5.65.2 0 .4 0 .6.02C16.45 6.08 13.25 4.2 9.4 4.2z"/>' +
      '<path d="M16.5 9.6c-3.04 0-5.5 2.05-5.5 4.58 0 2.52 2.46 4.57 5.5 4.57.74 0 1.44-.12 2.08-.34L21 19.6l-.58-2.08c.98-.83 1.58-1.98 1.58-3.34 0-2.53-2.46-4.58-5.5-4.58z"/>',

    sms:
      '<path d="M4.5 4.8h15A2.2 2.2 0 0 1 21.7 7v8.6a2.2 2.2 0 0 1-2.2 2.2H8.4l-4.6 3.4v-3.4H4.5a2.2 2.2 0 0 1-2.2-2.2V7a2.2 2.2 0 0 1 2.2-2.2z"/>' +
      '<path d="M7.5 9.8h9M7.5 13.3h5.6"/>',

    clipboard:
      '<rect x="8.8" y="2.5" width="6.4" height="3.6" rx="1.1"/>' +
      '<path d="M8.8 4.2H6.2A2.2 2.2 0 0 0 4 6.4v12.9a2.2 2.2 0 0 0 2.2 2.2h11.6A2.2 2.2 0 0 0 20 19.3V6.4a2.2 2.2 0 0 0-2.2-2.2h-2.6"/>' +
      '<path d="M8.4 11.2h7.2M8.4 15.2h4.8"/>',

    bell:
      '<path d="M6 9.2a6 6 0 1 1 12 0c0 5.1 2.2 6.8 2.2 6.8H3.8S6 14.3 6 9.2z"/>' +
      '<path d="M10.1 19.4a2.1 2.1 0 0 0 3.8 0"/>',

    clock:
      '<circle cx="12" cy="12.6" r="8.1"/>' +
      '<path d="M12 8.2v4.6l3.1 1.8"/>' +
      '<path d="M4.6 3.4L2.4 5.6M19.4 3.4l2.2 2.2"/>',

    calendar:
      '<rect x="3.2" y="4.6" width="17.6" height="16.4" rx="2.4"/>' +
      '<path d="M8 2.6v3.8M16 2.6v3.8M3.2 9.6h17.6"/>' +
      '<path d="M8.2 13.6h.02M12 13.6h.02M15.8 13.6h.02M8.2 17.1h.02M12 17.1h.02"/>',

    car:
      '<path d="M4.8 15.2l1.55-5.1A2.3 2.3 0 0 1 8.55 8.5h6.9a2.3 2.3 0 0 1 2.2 1.6l1.55 5.1"/>' +
      '<rect x="3" y="15" width="18" height="4.2" rx="1.6"/>' +
      '<path d="M5.6 19.2v1.6M18.4 19.2v1.6"/>' +
      '<circle cx="6.8" cy="17.1" r="0.8" fill="currentColor" stroke="none"/>' +
      '<circle cx="17.2" cy="17.1" r="0.8" fill="currentColor" stroke="none"/>',

    package:
      '<path d="M12 2.6l8.4 4.75v9.3L12 21.4l-8.4-4.75v-9.3L12 2.6z"/>' +
      '<path d="M3.6 7.35L12 12.1l8.4-4.75M12 12.1v9.3M7.8 4.95l8.4 4.75"/>',

    wallet:
      '<path d="M3.5 7.2A2.4 2.4 0 0 1 5.9 4.8h12.4A1.7 1.7 0 0 1 20 6.5v1.3"/>' +
      '<rect x="3.5" y="7.8" width="17.3" height="12.2" rx="2.4"/>' +
      '<path d="M15.8 13.9h5"/>' +
      '<circle cx="16.2" cy="13.9" r="0.9" fill="currentColor" stroke="none"/>',

    checkSquare:
      '<rect x="3.4" y="3.4" width="17.2" height="17.2" rx="4.2"/>' +
      '<path d="M8.1 12.3l2.6 2.6 5.3-5.5"/>',

    fileDoc:
      '<path d="M14 2.6H6.6A2.4 2.4 0 0 0 4.2 5v14a2.4 2.4 0 0 0 2.4 2.4h10.8a2.4 2.4 0 0 0 2.4-2.4V8.4L14 2.6z"/>' +
      '<path d="M14 2.6v5.8h5.8M8.2 13h7.6M8.2 16.8h5.2"/>',

    filePdf:
      '<path d="M14 2.6H6.6A2.4 2.4 0 0 0 4.2 5v14a2.4 2.4 0 0 0 2.4 2.4h10.8a2.4 2.4 0 0 0 2.4-2.4V8.4L14 2.6z"/>' +
      '<path d="M14 2.6v5.8h5.8"/>' +
      '<path d="M8.4 16.8c1.5-3.1 3.2-5.4 3-6.4-.2-1-1.3-.8-1.1.4.4 2.2 3.3 4.7 5.3 4.8 1.1.1 1.3-.9.2-1.2-1.8-.5-6.1.8-7.4 2.4z"/>',

    fileSheet:
      '<path d="M14 2.6H6.6A2.4 2.4 0 0 0 4.2 5v14a2.4 2.4 0 0 0 2.4 2.4h10.8a2.4 2.4 0 0 0 2.4-2.4V8.4L14 2.6z"/>' +
      '<path d="M14 2.6v5.8h5.8"/>' +
      '<rect x="7.6" y="11.4" width="8.8" height="6.4" rx="1"/>' +
      '<path d="M7.6 14.6h8.8M11.6 11.4v6.4"/>',

    fileArchive:
      '<path d="M14 2.6H6.6A2.4 2.4 0 0 0 4.2 5v14a2.4 2.4 0 0 0 2.4 2.4h10.8a2.4 2.4 0 0 0 2.4-2.4V8.4L14 2.6z"/>' +
      '<path d="M14 2.6v5.8h5.8M9.8 7h1.2M8.8 9.8h1.2M9.8 12.6h1.2"/>' +
      '<rect x="8.7" y="15" width="2.6" height="3.2" rx="0.8"/>',

    cloud:
      '<path d="M17.4 19H7.1a4.5 4.5 0 0 1-.68-8.95A5.9 5.9 0 0 1 18 11.1a3.9 3.9 0 0 1-.6 7.9z"/>',

    cloudCheck:
      '<path d="M17.4 19H7.1a4.5 4.5 0 0 1-.68-8.95A5.9 5.9 0 0 1 18 11.1a3.9 3.9 0 0 1-.6 7.9z"/>' +
      '<path d="M9.3 14.3l2 2 3.8-3.8"/>',

    arrowUpRight:
      '<path d="M7 17L17 7M8.4 7H17v8.6"/>',

    externalLink:
      '<path d="M14 4h6v6M20 4l-9.4 9.4"/>' +
      '<path d="M18 13.6V18a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4.4"/>',

    locate:
      '<circle cx="12" cy="12" r="7"/>' +
      '<circle cx="12" cy="12" r="2.3"/>' +
      '<path d="M12 2.4V5M12 19v2.6M2.4 12H5M19 12h2.6"/>',

    lock:
      '<rect x="4.6" y="10.5" width="14.8" height="10.4" rx="2.4"/>' +
      '<path d="M8 10.5V7.3a4 4 0 0 1 8 0v3.2"/>' +
      '<circle cx="12" cy="15.7" r="1.2"/>',

    unlock:
      '<rect x="4.6" y="10.5" width="14.8" height="10.4" rx="2.4"/>' +
      '<path d="M8 10.5V7.1a4 4 0 0 1 7.5-1.9"/>' +
      '<circle cx="12" cy="15.7" r="1.2"/>',

    fingerprint:
      '<path d="M12 11v4.4c0 2-.8 3.8-2 5"/>' +
      '<path d="M8.5 11.2a3.5 3.5 0 0 1 7 0v2.6c0 1.8-.4 3.5-1.2 5"/>' +
      '<path d="M5.5 11.5a6.5 6.5 0 0 1 13 0v1.8"/>' +
      '<path d="M5.7 15.2c-.2 1.3-.7 2.6-1.4 3.7"/>' +
      '<path d="M8.5 14.2c0 1.8-.6 3.6-1.8 5"/>' +
      '<path d="M12 2.8a9.2 9.2 0 0 1 7.4 3.7"/>',

    copy:
      '<rect x="8.6" y="8.6" width="11.4" height="11.4" rx="2.2"/>' +
      '<path d="M5.4 15.4H5A2.2 2.2 0 0 1 2.8 13.2V5A2.2 2.2 0 0 1 5 2.8h8.2A2.2 2.2 0 0 1 15.4 5v.4"/>',

    trash:
      '<path d="M4.2 6.5h15.6M9.5 6.5V4.4A1.4 1.4 0 0 1 10.9 3h2.2a1.4 1.4 0 0 1 1.4 1.4v2.1"/>' +
      '<path d="M6.4 6.5l.85 12.2a2 2 0 0 0 2 1.85h5.5a2 2 0 0 0 2-1.85L17.6 6.5"/>' +
      '<path d="M10.1 10.8v5.4M13.9 10.8v5.4"/>',

    check:
      '<path d="M4.8 12.6l4.6 4.6L19.4 7.2"/>',

    plus:
      '<path d="M12 5v14M5 12h14"/>',

    search:
      '<circle cx="10.8" cy="10.8" r="6.7"/>' +
      '<path d="M15.9 15.9L20.4 20.4"/>',

    camera:
      '<path d="M3.4 8.6A2.2 2.2 0 0 1 5.6 6.4h2.1l1.4-2h5.8l1.4 2h2.1a2.2 2.2 0 0 1 2.2 2.2v8.8a2.2 2.2 0 0 1-2.2 2.2H5.6a2.2 2.2 0 0 1-2.2-2.2V8.6z"/>' +
      '<circle cx="12" cy="12.8" r="3.4"/>',

    sliders:
      '<path d="M4 6.5h10M18 6.5h2M4 12h4M12 12h8M4 17.5h12"/>' +
      '<circle cx="16" cy="6.5" r="2"/>' +
      '<circle cx="10" cy="12" r="2"/>' +
      '<circle cx="18" cy="17.5" r="2"/>',

    bolt:
      '<path d="M13.2 2.6L5.1 13.4h6.3l-.6 8 8.1-10.8h-6.3l.6-8z"/>',

    eye:
      '<path d="M2.2 12s3.5-6.4 9.8-6.4 9.8 6.4 9.8 6.4-3.5 6.4-9.8 6.4S2.2 12 2.2 12z"/>' +
      '<circle cx="12" cy="12" r="2.8"/>',

    send:
      '<path d="M20.8 3.2L10.2 13.8M20.8 3.2l-6.6 17.6-4-7-7-4 17.6-6.6z"/>',

    close:
      '<path d="M6.4 6.4l11.2 11.2M17.6 6.4L6.4 17.6"/>',

    refresh:
      '<path d="M20 11a8 8 0 0 0-14.2-4.9L4 8M4 3.8V8h4.2"/>' +
      '<path d="M4 13a8 8 0 0 0 14.2 4.9L20 16M20 20.2V16h-4.2"/>',

    user:
      '<circle cx="12" cy="8.1" r="3.8"/>' +
      '<path d="M4.8 19.8a7.5 7.5 0 0 1 14.4 0"/>',

    heart:
      '<path d="M12 20.2s-7.4-4.7-9.1-9.5A5.2 5.2 0 0 1 12 6.8a5.2 5.2 0 0 1 9.1 3.9c-1.7 4.8-9.1 9.5-9.1 9.5z"/>',

    box:
      '<rect x="3.2" y="4.2" width="17.6" height="4" rx="1.2"/>' +
      '<path d="M4.6 8.2v10a2.2 2.2 0 0 0 2.2 2.2h10.4a2.2 2.2 0 0 0 2.2-2.2v-10"/>' +
      '<path d="M10 12.2h4"/>'
  };

  // Convenient aliases for seamless interoperability
  var IconAliases = {
    sparkles: "sparkle",
    shield: "shieldVault",
    vault: "shieldVault",
    folder: "folderNas",
    nas: "folderNas",
    chat: "chatOrb",
    message: "sms",
    notif: "bell",
    notification: "bell",
    alarm: "clock",
    timer: "clock",
    file: "fileDoc",
    doc: "fileDoc",
    docx: "fileDoc",
    pdf: "filePdf",
    xls: "fileSheet",
    xlsx: "fileSheet",
    zip: "fileArchive",
    settings: "sliders",
    gear: "sliders",
    zap: "bolt",
    x: "close"
  };

  function auraIcon(name, size, extraClass) {
    var key = AuraIcons[name] ? name : (IconAliases[name] || "sparkle");
    var body = AuraIcons[key] || AuraIcons.sparkle;
    var px = Number(size) > 0 ? Number(size) : 16;
    var cls = "aura-svg" + (extraClass ? " " + String(extraClass).trim() : "");
    return (
      '<svg width="' + px + '" height="' + px + '" viewBox="0 0 24 24" ' +
      'fill="none" stroke="currentColor" stroke-width="1.85" ' +
      'stroke-linecap="round" stroke-linejoin="round" ' +
      'class="' + cls + '" aria-hidden="true">' +
      body +
      "</svg>"
    );
  }

  global.AuraIcons = AuraIcons;
  global.auraIcon = auraIcon;
})(typeof window !== "undefined" ? window : globalThis);
