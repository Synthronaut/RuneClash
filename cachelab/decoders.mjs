// Import only the binary decoders. Skip the upstream index registry, which
// initializes a native graphics package even when decoding only geometry.
import {registerHooks} from 'node:module'
const hooks=registerHooks({load(url,context,next){
 if(url.endsWith('/osrscachereader/src/cacheReader/cacheTypes/IndexType.js'))
  return {format:'module',shortCircuit:true,source:'export default {FRAMEMAPS:{id:1},FRAMES:{id:0},CONFIGS:{id:2}}'}
 if(url.endsWith('/osrscachereader/src/cacheReader/cacheTypes/ConfigType.js'))
  return {format:'module',shortCircuit:true,source:'export default {SEQUENCE:{id:12}}'}
 return next(url,context)
}})
const modules=['Model','Frames','Framemap','Kit','Map','Overlay','SpotAnim','Texture']
export const [ModelLoader,FramesLoader,FramemapLoader,KitLoader,MapLoader,OverlayLoader,SpotAnimLoader,TextureLoader]=await Promise.all(modules.map(async name=>
 (await import('./node_modules/osrscachereader/src/cacheReader/loaders/'+name+'Loader.js')).default))
hooks.deregister()
