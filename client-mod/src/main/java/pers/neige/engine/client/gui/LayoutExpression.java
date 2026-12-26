package pers.neige.engine.client.gui;

import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Function;

/** Bounded layout math. The program contains literals and opaque variable names only.
 * References are resolved by the owning view, never by running a server or client script. */
public final class LayoutExpression {
    private interface Node { String apply(Function<String,String> values); }
    private record Term(Node body,int depth) {}
    private final Node root;
    private LayoutExpression(Node root){this.root=root;}

    public static LayoutExpression compile(List<String> program) {
        if(program==null||program.isEmpty()||program.size()>256)throw new IllegalArgumentException("program size");
        var stack=new ArrayDeque<Term>();
        for(String op:program) {
            if(op==null||op.isEmpty()||op.length()>256)throw new IllegalArgumentException("token");
            var prefix=op.charAt(0);
            if(prefix=='$'||prefix=='#'||prefix=='\''){
                var operand=op.substring(1);
                if(prefix=='$'&&operand.isBlank())throw new IllegalArgumentException("reference");
                if(prefix=='#') number(operand);
                stack.push(new Term(prefix=='$'?map->resolve(map,operand):map->operand,1));
                continue;
            }
            int arity=switch(op){
                case "neg","!","ceil","floor","abs","round"->1;
                case "+","-","*","/","=","!=","<","<=",">",">=","||","&&","min","max",
                        "str","notStr","exist","notExist"->2;
                case "if"->3;
                default->throw new IllegalArgumentException("invalid operator");
            };
            if(stack.size()<arity)throw new IllegalArgumentException("operands");
            Node[] part=new Node[arity];
            int depth=0;
            for(int i=arity-1;i>=0;i--){
                var t=stack.pop();
                part[i]=t.body;depth=Math.max(depth,t.depth);
            }
            if(depth>=64)throw new IllegalArgumentException("nesting");
            stack.push(new Term(map->run(op,part,map),depth+1));
        }
        if(stack.size()!=1)throw new IllegalArgumentException("incomplete");
        return new LayoutExpression(stack.pop().body);
    }
    public double value(Function<String,String> values){return number(root.apply(values));}
    public boolean enabled(Function<String,String> values){return truth(root.apply(values));}
    private static String resolve(Function<String,String> map,String key){
        String value=map.apply(key);
        if(value==null||value.length()>4096)throw new IllegalArgumentException("unresolved layout reference "+key);
        return value;
    }
    private static double number(String s){
        if("true".equalsIgnoreCase(s))return 1;
        if("false".equalsIgnoreCase(s))return 0;
        if(s.isBlank()||s.length()>64)throw new IllegalArgumentException("number required");
        double value=Double.parseDouble(s);
        if(!Double.isFinite(value)||Math.abs(value)>1.0e15)throw new IllegalArgumentException("numeric range");
        return value;
    }
    private static boolean truth(String s){
        if(s.isEmpty())return false;
        return number(s)!=0;
    }
    private static String format(double x){
        if(!Double.isFinite(x)||Math.abs(x)>1.0e15)throw new IllegalArgumentException("numeric range");
        return x==(long)x?Long.toString((long)x):Double.toString(x);
    }
    private static String run(String op,Node[] p,Function<String,String> map){
        String a=p[0].apply(map);
        // These three forms intentionally skip branches. A hidden panel may have no data.
        if(op.equals("if"))return p[truth(a)?1:2].apply(map);
        if(op.equals("&&"))return Boolean.toString(truth(a)&&truth(p[1].apply(map)));
        if(op.equals("||"))return Boolean.toString(truth(a)||truth(p[1].apply(map)));
        String b=p.length>1?p[1].apply(map):"";
        return switch(op){
            case "!"->Boolean.toString(!truth(a));
            case "neg"->format(-number(a));
            case "floor"->format(Math.floor(number(a)));
            case "ceil"->format(Math.ceil(number(a)));
            case "abs"->format(Math.abs(number(a)));
            case "round"->format(Math.round(number(a)));
            case "str","notStr"->Boolean.toString(a.equals(b)!=op.equals("notStr"));
            case "exist","notExist"->Boolean.toString((b.isEmpty()?a.isEmpty():a.contains(b))!=op.equals("notExist"));
            case "+"->format(number(a)+number(b));
            case "-"->format(number(a)-number(b));
            case "*"->format(number(a)*number(b));
            case "/"->format(number(a)/number(b));
            case "min"->format(Math.min(number(a),number(b)));
            case "max"->format(Math.max(number(a),number(b)));
            case "="->Boolean.toString(number(a)==number(b));
            case "!="->Boolean.toString(number(a)!=number(b));
            case "<"->Boolean.toString(number(a)<number(b));
            case ">"->Boolean.toString(number(a)>number(b));
            case "<="->Boolean.toString(number(a)<=number(b));
            case ">="->Boolean.toString(number(a)>=number(b));
            default->throw new IllegalArgumentException("operator");
        };
    }
}
