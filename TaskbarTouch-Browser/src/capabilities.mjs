/** This list reflects commands implemented by commands.mjs, not permissions granted to random extensions. */
export const CAPABILITIES = Object.freeze([
  'activateTab','moveTab','minimizeWindow','closeTab','toggleMaximizeWindow',
  'touchTab','layoutTab','optionalFavorite','touchModes','windowState','sessionIdentity'
]);
export function capabilityInfo(runtime) {
  let version = '';
  try { version = String(runtime.getManifest?.().version || ''); } catch {}
  return {version, extensionId:String(runtime.id || ''), capabilities:[...CAPABILITIES]};
}
