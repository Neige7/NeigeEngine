package pers.neige.engine.client.gui;

/** A fresh cursor per container, in unrounded logical coordinates. Invisible children
 * do not reserve a cell. Padding precedes every child, gap only separates siblings. */
public final class FlowLayout {
    public record Offset(double x,double y) {}
    private final boolean vertical;
    private final boolean nowrap;
    private final double length,gap,crossGap,fill,crossFill;
    private double along,cross,thick;
    private boolean occupied;

    public FlowLayout(boolean vertical,boolean nowrap,double width,double height,
                      double gapX,double gapY,double fillX,double fillY) {
        this.vertical=vertical;
        this.nowrap=nowrap;
        length=finite(vertical?height:width);
        gap=finite(vertical?gapY:gapX);
        crossGap=finite(vertical?gapX:gapY);
        fill=finite(vertical?fillY:fillX);
        crossFill=finite(vertical?fillX:fillY);
    }
    private static double finite(double n){
        if(!Double.isFinite(n)||Math.abs(n)>1e7)throw new IllegalArgumentException("layout bounds");
        return n;
    }
    public Offset add(double width,double height) {
        if(width<0||height<0)throw new IllegalArgumentException("negative extent");
        double size=finite(vertical?height:width),breadth=finite(vertical?width:height);
        double start=along+(occupied?gap:0)+fill;
        if(occupied&&!nowrap&&length>0&&start+size>length+1e-7){
            cross=finite(cross+thick+crossGap);
            thick=0;start=fill;
        }
        double side=cross+crossFill;
        thick=Math.max(thick,breadth+crossFill);
        along=finite(start+size);
        occupied=true;
        return vertical?new Offset(side,start):new Offset(start,side);
    }
}
