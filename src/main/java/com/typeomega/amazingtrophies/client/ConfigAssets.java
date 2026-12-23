package com.typeomega.amazingtrophies.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.typeomega.amazingtrophies.AmazingTrophies;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraftforge.event.AddPackFindersEvent;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

final class ConfigAssets extends AbstractPackResources {
    private static final String DOMAIN=AmazingTrophies.MOD_ID;
    private static final String TITLE="Amazing Trophies Custom Assets";
    private static final String META="{\"pack\":{\"description\":\"Amazing Trophies Custom Assets\",\"pack_format\":15}}";
    private final Map<ResourceLocation,IoSupplier<InputStream>> assets=new TreeMap<>();

    static void discover(AddPackFindersEvent event) {
        if(event.getPackType()!=PackType.CLIENT_RESOURCES) return;
        event.addRepositorySource(out->{
            Pack pack=Pack.readMetaAndCreate(DOMAIN+":custom_assets",Component.literal(TITLE), true,
                ConfigAssets::new, PackType.CLIENT_RESOURCES, Pack.Position.TOP, PackSource.BUILT_IN);
            if(pack!=null) out.accept(pack);
        });
    }

    ConfigAssets(String name) {
        super(name,true);
        Path path=AmazingTrophies.CONFIG_DIR;
        try {
            for(String dir:List.of("models","textures/blocks","lang")) Files.createDirectories(path.resolve(dir));
            Path root=path.toRealPath();
            try(var files=Files.walk(root)) {
                files.filter(p->Files.isRegularFile(p,java.nio.file.LinkOption.NOFOLLOW_LINKS)).sorted().forEach(p->{
                    String relative=root.relativize(p).toString().replace('\\','/');
                    if(relative.startsWith("achievements/") || relative.startsWith("trophies/")) return;
                    if(relative.startsWith("lang/") && relative.endsWith(".lang")) {
                        ResourceLocation id=ResourceLocation.tryBuild(DOMAIN,relative.substring(0,relative.length()-5).toLowerCase(Locale.ROOT)+".json");
                        if(id!=null) assets.putIfAbsent(id,()->legacyLang(p));
                    } else {
                        ResourceLocation id=ResourceLocation.tryBuild(DOMAIN,relative);
                        if(id!=null) assets.put(id,()->Files.newInputStream(p));
                    }
                });
            }
        } catch(IOException e){ClientTrophies.LOG.warn("Cannot index trophy configuration assets: {}",e.toString());}
    }
    private static InputStream legacyLang(Path path) throws IOException {
        JsonObject json=new JsonObject();
        for(String line:Files.readAllLines(path,StandardCharsets.UTF_8)) {
            if(line.isEmpty() || line.startsWith("#")) continue;
            int split=line.indexOf('=');
            if(split>0) json.addProperty(line.substring(0,split),line.substring(split+1));
        }
        return utf8(new Gson().toJson(json));
    }
    private static InputStream utf8(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }
    @Override @Nullable public IoSupplier<InputStream> getRootResource(String... parts){
        return parts.length==1 && parts[0].equals("pack.mcmeta") ? ()->utf8(META):null;
    }
    @Override @Nullable public IoSupplier<InputStream> getResource(PackType type,ResourceLocation id){
        return type==PackType.CLIENT_RESOURCES ? assets.get(id):null;
    }
    @Override public void listResources(PackType type,String ns,String prefix,ResourceOutput output){
        if(type!=PackType.CLIENT_RESOURCES || !ns.equals(DOMAIN)) return;
        assets.forEach((key,value)->{
            if(prefix.isEmpty() || key.getPath().startsWith(prefix+"/")) output.accept(key,value);
        });
    }
    @Override public Set<String> getNamespaces(PackType type) {return type==PackType.CLIENT_RESOURCES?Set.of(DOMAIN):Set.of();}
    @Override public void close() {}
}
