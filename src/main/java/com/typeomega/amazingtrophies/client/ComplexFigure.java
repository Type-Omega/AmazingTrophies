package com.typeomega.amazingtrophies.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.typeomega.amazingtrophies.condition.LegacyNames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.RenderTypeHelper;
import net.minecraftforge.client.model.data.ModelData;
import java.util.*;

final class ComplexFigure extends Models.Pedestal {
    private int width,height,depth;
    private float scale;
    private record Part(BlockState state,int x,int y,int z,boolean offset,int hidden){}
    private record Shape(BlockState state,int hidden){}
    private record Layer(RenderType type,List<BakedQuad> quads){}
    private final List<Part> parts=new ArrayList<>();
    private final Map<Shape,List<Layer>> surfaces=new HashMap<>();
    private static final boolean CACHE=!Boolean.getBoolean("amazingtrophies.disableVBO");

    @Override public void parse(String id,JsonObject json) {
        var keys=new HashMap<Character,BlockState>();
        var skips=new HashSet<Character>();
        JsonObject metadata=json.getAsJsonObject("metadata");
        json.getAsJsonObject("keys").entrySet().forEach(e->{
            int m=metadata!=null && metadata.has(e.getKey()) ? metadata.get(e.getKey()).getAsInt():0;
            keys.put(e.getKey().charAt(0),LegacyNames.blockState(e.getValue().getAsString(),m));
        });
        JsonElement s=json.get("skipHalfOffset");
        if(s!=null && !s.isJsonNull()) {
            if(s.isJsonArray()) for(JsonElement e:s.getAsJsonArray()) skips.add(e.getAsString().charAt(0));
            else skips.add(s.getAsString().charAt(0));
        }
        var src=json.getAsJsonArray("structure");
        if(src==null || src.isEmpty() || src.get(0).getAsJsonArray().isEmpty()) throw new IllegalArgumentException("Empty structure");
        boolean transpose=json.has("transpose")&&json.get("transpose").getAsBoolean();
        int outer=src.size(),inner=src.get(0).getAsJsonArray().size();
        depth=src.get(0).getAsJsonArray().get(0).getAsString().length();
        width=transpose?inner:outer; height=transpose?outer:inner;
        if(depth==0 || (long)width*height*depth>2_097_152L) throw new IllegalArgumentException("Invalid structure dimensions");
        char[][][] cells=new char[width][height][depth];
        for(int a=0;a<outer;a++) {
            var row=src.get(a).getAsJsonArray();
            if(row.size()!=inner) throw new IllegalArgumentException("Ragged structure height");
            for(int b=0;b<inner;b++) {
                String line=row.get(b).getAsString();
                if(line.length()!=depth) throw new IllegalArgumentException("Ragged structure row");
                int x=transpose?b:a,y=height-1-(transpose?a:b);
                for(int z=0;z<depth;z++) {
                    char key=line.charAt(z);
                    if(!Character.isSpaceChar(key) && !keys.containsKey(key)) throw new IllegalArgumentException("Unknown structure key "+key);
                    cells[x][y][z]=Character.isSpaceChar(key)?' ':key;
                }
            }
        }
        for(int x=0;x<width;x++) for(int y=0;y<height;y++) for(int z=0;z<depth;z++) {
            char key=cells[x][y][z];
            if(key==' ') continue;
            int mask=0;
            for(Direction d:Direction.values()) {
                int i=x+d.getStepX(),j=y+d.getStepY(),k=z+d.getStepZ();
                if(i<0||j<0||k<0||i>=width||j>=height||k>=depth||cells[i][j][k]==' ') continue;
                var state=keys.get(cells[i][j][k]);
                if(state.isSolidRender(EmptyBlockGetter.INSTANCE,BlockPos.ZERO)) mask|=1<<d.ordinal();
            }
            if(mask!=63) parts.add(new Part(keys.get(key),x,y,z,skips.contains(key),mask));
        }
        scale=Math.min(.75F/Math.max(width,depth),.6875F/height);
    }

    private List<Layer> bake(Shape shape) {
        var model=Minecraft.getInstance().getBlockRenderer().getBlockModel(shape.state);
        var random=RandomSource.create(42);
        List<Layer> layers=new ArrayList<>();
        for(var type:model.getRenderTypes(shape.state,random,ModelData.EMPTY)) {
            List<BakedQuad> quads=new ArrayList<>();
            for(Direction d:Direction.values()) {
                if((shape.hidden&(1<<d.ordinal()))!=0) continue;
                random.setSeed(42);quads.addAll(model.getQuads(shape.state,d,random,ModelData.EMPTY,type));
            }
            random.setSeed(42);quads.addAll(model.getQuads(shape.state,null,random,ModelData.EMPTY,type));
            layers.add(new Layer(RenderTypeHelper.getEntityRenderType(type,false),List.copyOf(quads)));
        }
        return List.copyOf(layers);
    }
    @Override public void render(PoseStack p,MultiBufferSource b,int light,int overlay,int rot,String name,long time,float dt) {
        super.render(p,b,light,overlay,rot,name,time,dt);
        p.pushPose();
        try {
            p.translate(0,-.1875,0);
            p.mulPose(Axis.YP.rotationDegrees(rot*22.5F-90));
            p.scale(scale,scale,scale);
            p.translate(-width*.5,0,-depth*.5);
            var mc=Minecraft.getInstance();
            for(Part part:parts) {
                p.pushPose();
                try {
                    var state=part.state;
                    double shift=part.offset?.5:0;
                    p.translate(part.x+shift,part.y+shift,part.z+shift);
                    if(state.getRenderShape()!=RenderShape.MODEL) {
                        mc.getBlockRenderer().renderSingleBlock(state,p,b,light,overlay,ModelData.EMPTY,null);
                        continue;
                    }
                    Shape key=new Shape(state,part.hidden);
                    var layers=CACHE ? surfaces.computeIfAbsent(key,this::bake):bake(key);
                    for(Layer layer:layers) {
                        var out=b.getBuffer(layer.type);
                        for(BakedQuad quad:layer.quads) {
                            int c=quad.isTinted()?mc.getBlockColors().getColor(state,null,null,quad.getTintIndex()):0xffffff;
                            out.putBulkData(p.last(),quad,((c>>16)&255)/255F,((c>>8)&255)/255F,(c&255)/255F,1,light,overlay,true);
                        }
                    }
                } finally {p.popPose();}
            }
        } finally {p.popPose();}
    }
    @Override public AABB getRenderBoundingBox(double x,double y,double z) {return new AABB(x-.75,y-.5,z-.75,x+.75,y+.5,z+.75);}
}
