package com.typeomega.amazingtrophies.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.w3c.dom.Element;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipInputStream;

interface ModelGeometry {
    void draw(PoseStack pose, VertexConsumer out, int light, int overlay);

    Map<ResourceLocation,ModelGeometry> CACHE = new HashMap<>();
    static ModelGeometry load(ResourceLocation location) {
        return CACHE.computeIfAbsent(location, key -> {
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(key)) {
                if (key.getPath().endsWith(".obj")) return parseObj(in);
                if (key.getPath().endsWith(".tcn")) return parseTechne(in);
                throw new IOException("Unsupported model extension");
            } catch (Exception ex) {
                ClientTrophies.LOG.warn("Cannot load trophy mesh {}: {}", key, ex.toString());
                return (pose, out, light, overlay) -> {};
            }
        });
    }

    record Vertex(Vector3f position, float u, float v, Vector3f normal) {}
    static ModelGeometry parseObj(InputStream in) throws IOException {
        List<Vector3f> positions = new ArrayList<>();
        List<float[]> coords = new ArrayList<>();
        List<Vertex> quads = new ArrayList<>();
        try (var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                int comment = line.indexOf('#');
                if (comment >= 0) line = line.substring(0, comment);
                String[] w = line.strip().split("\\s+");
                switch (w[0]) {
                    case "v" -> positions.add(new Vector3f(Float.parseFloat(w[1]),Float.parseFloat(w[2]),Float.parseFloat(w[3])));
                    case "vt" -> coords.add(new float[]{Float.parseFloat(w[1]), 1-Float.parseFloat(w[2])});
                    case "f" -> {
                        int count = w.length-1;
                        if (count < 3 || count > 256) throw new IOException("Invalid face vertex count");
                        Vector3f[] p = new Vector3f[count];
                        float[][] uv = new float[count][];
                        float u=0, v=0;
                        for(int i=0;i<count;i++) {
                            String[] idx=w[i+1].split("/",-1);
                            p[i]=positions.get(index(idx[0],positions.size()));
                            uv[i]= idx.length>1 && !idx[1].isEmpty() ? coords.get(index(idx[1],coords.size())) : new float[]{0,0};
                            u+=uv[i][0]; v+=uv[i][1];
                        }
                        Vector3f n = new Vector3f(p[1]).sub(p[0]).cross(new Vector3f(p[2]).sub(p[0]));
                        if(n.lengthSquared()==0) continue;
                        n.normalize();
                        Vertex[] verts=new Vertex[count];
                        for(int i=0;i<count;i++) {
                            float tu=uv[i][0],tv=uv[i][1];
                            // Forge 1.7 insets each UV toward its face center to avoid edge bleeding.
                            verts[i]=new Vertex(p[i],tu+(tu>u/count?-.0005F:.0005F),tv+(tv>v/count?-.0005F:.0005F),n);
                        }
                        if(count==4) Collections.addAll(quads,verts);
                        else for(int i=1;i<count-1;i++) Collections.addAll(quads,verts[0],verts[i],verts[i+1],verts[i+1]);
                    }
                    default -> {}
                }
            }
        }
        if(quads.isEmpty()) throw new IOException("OBJ has no faces");
        return (pose,out,light,overlay) -> {
            var matrix=pose.last();
            for(Vertex vertex:quads) {
                Vector3f p=vertex.position, n=vertex.normal;
                out.vertex(matrix.pose(),p.x,p.y,p.z).color(255,255,255,255).uv(vertex.u,vertex.v)
                    .overlayCoords(overlay).uv2(light).normal(matrix.normal(),n.x,n.y,n.z).endVertex();
            }
        };
    }
    private static int index(String value,int size) {
        int raw=Integer.parseInt(value);
        return raw>0 ? raw-1 : size+raw;
    }

    record Part(ModelPart.Cube cube,float[] pos,float[] rot) {}
    static ModelGeometry parseTechne(InputStream in) throws Exception {
        byte[] xml=null;
        try(var zip=new ZipInputStream(in)) {
            for(var e=zip.getNextEntry(); e!=null; e=zip.getNextEntry()) {
                if("model.xml".equals(e.getName())) {
                    xml=zip.readNBytes(8*1024*1024+1);
                    if(xml.length>8*1024*1024) throw new IOException("Techne model.xml too large");
                    break;
                }
            }
        }
        if(xml==null) throw new IOException("Techne model.xml missing");
        var factory=DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
        factory.setXIncludeAware(false);
        var doc=factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        if(doc.getElementsByTagName("Techne").getLength()==0 || doc.getElementsByTagName("Model").getLength()==0) throw new IOException("Missing Techne model");
        var dim=doc.getElementsByTagName("TextureSize");
        float[] tex=dim.getLength()==0 ? new float[]{64,32}:numbers(dim.item(0).getTextContent(),2);
        Map<String,Part> parts=new LinkedHashMap<>();
        var shapes=doc.getElementsByTagName("Shape");
        for(int i=0;i<shapes.getLength();i++) {
            Element e=(Element)shapes.item(i);
            String type=e.getAttribute("type");
            if(!type.isEmpty()&&!type.equals("d9e621f7-957f-4b77-b1ae-20dcd0da7751")&&!type.equals("de81aa14-bd60-4228-8d8d-5238bcd3caaa")) continue;
            float[] offset=numbers(field(e,"Offset"),3), pos=numbers(field(e,"Position"),3), rot=numbers(field(e,"Rotation"),3),
                size=numbers(field(e,"Size"),3), uv=numbers(field(e,"TextureOffset"),2);
            boolean mirror=field(e,"IsMirrored").equalsIgnoreCase("true");
            var cube=new ModelPart.Cube((int)uv[0],(int)uv[1],offset[0],offset[1],offset[2],size[0],size[1],size[2],0,0,0,mirror,tex[0],tex[1],EnumSet.allOf(Direction.class));
            parts.put(e.hasAttribute("name")?e.getAttribute("name"):"#"+i,new Part(cube,pos,rot));
        }
        return (pose,out,light,overlay) -> {
            for(Part part:parts.values()) {
                pose.pushPose();
                try {
                    float[] p=part.pos,r=part.rot;
                    pose.translate(p[0],p[1]-23.4F,p[2]);
                    pose.mulPose(Axis.YP.rotationDegrees(r[1]));
                    pose.mulPose(Axis.XP.rotationDegrees(r[0]));
                    pose.mulPose(Axis.ZP.rotationDegrees(r[2]));
                    // Techne's old renderWithRotation uses 1.0, not the usual 1/16.
                    pose.scale(16,16,16);
                    part.cube.compile(pose.last(),out,light,overlay,1,1,1,1);
                } finally {pose.popPose();}
            }
        };
    }
    private static String field(Element e,String k) {
        var nodes=e.getElementsByTagName(k);
        return nodes.getLength()>0?nodes.item(0).getTextContent().trim():"";
    }
    private static float[] numbers(String raw,int count) throws IOException {
        String[] s=raw.trim().split(",");
        if(s.length!=count) throw new IOException("Invalid coordinate: "+raw);
        float[] v=new float[count];
        for(int i=0;i<count;i++) v[i]=Float.parseFloat(s[i].trim());
        return v;
    }
}
