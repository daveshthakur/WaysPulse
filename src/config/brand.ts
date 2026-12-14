/**
 * Single source of truth for RoadPulse brand identity (Web / PWA / SEO companion config).
 * Update APP_NAME, TAGLINE, or SITE_URL here for a one-line brand update.
 */
export const APP_NAME = "RoadPulse";
export const TAGLINE = "Live traffic and speed camera alerts for every drive";

// TODO: Replace with your real production domain (no trailing slash).
export const SITE_URL = "https://YOUR-DOMAIN";

export const THEME_COLOR = "#0B1220";
export const LOGO_ALT = `${APP_NAME} logo`;

// 59 characters (under 60-character SEO guideline)
export const SEO_TITLE = `${APP_NAME}: Live Traffic, Speed Camera Alerts and Navigation`;

// 157 characters (within 140-160 character SEO meta description guideline)
export const SEO_DESCRIPTION = `${APP_NAME} delivers live traffic categories, speed camera alerts, smart route comparison, and long-trip mode so every drive stays faster, safer, and informed.`;

export const BRAND_ASSETS = {
  iconDark192: "/roadpulse-icon-dark-192.png",
  iconDark512: "/roadpulse-icon-dark-512.png",
  iconWhite192: "/roadpulse-icon-white-192.png",
  iconWhite512: "/roadpulse-icon-white-512.png",
  logoDark: "/roadpulse-logo-dark.png",
  logoLight: "/roadpulse-logo-light.png",
  ogImage: `${SITE_URL}/og-image.png`,
} as const;
