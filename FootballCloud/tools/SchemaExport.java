import java.lang.reflect.*;import java.util.*;import javax.persistence.*;
/** Emit the initial migration from reviewed JPA declarations. Never executes SQL. */
public final class SchemaExport {
 public static void main(String[] classes)throws Exception{
  System.out.println("-- V001: initial Football Cloud schema. Apply only to a new dedicated schema.\nSET NAMES utf8mb4;");
  for(String name:classes){Class<?> c=Class.forName(name);Table table=c.getAnnotation(Table.class);if(table==null)continue;List<String> columns=new ArrayList<String>(),keys=new ArrayList<String>();
   for(Field f:c.getFields()){if(Modifier.isStatic(f.getModifiers())||f.isAnnotationPresent(Transient.class))continue;Column col=f.getAnnotation(Column.class);String field=col!=null&&!col.name().isEmpty()?col.name():f.getName();Class<?> type=f.getType();String sqlType;
    if(col!=null&&!col.columnDefinition().isEmpty())sqlType=col.columnDefinition();else if(type==String.class)sqlType=f.isAnnotationPresent(Lob.class)?"LONGTEXT":"VARCHAR("+(col==null?255:col.length())+")";else if(type==long.class||type==Long.class)sqlType="BIGINT";else if(type==int.class||type==Integer.class)sqlType="INT";else if(type==boolean.class||type==Boolean.class)sqlType="BIT";else if(type==java.math.BigDecimal.class)sqlType="DECIMAL("+(col==null||col.precision()==0?18:col.precision())+","+(col==null?2:col.scale())+")";else throw new IllegalStateException("Unsupported field "+name+"."+field);
    boolean id=f.isAnnotationPresent(Id.class);String sql="`"+field+"` "+sqlType+(id||type.isPrimitive()||col!=null&&!col.nullable()?" NOT NULL":" NULL");if(f.isAnnotationPresent(GeneratedValue.class))sql+=" AUTO_INCREMENT";columns.add(sql);if(id)keys.add("PRIMARY KEY (`"+field+"`)");if(col!=null&&col.unique())keys.add("UNIQUE KEY (`"+field+"`)");
   }
   for(UniqueConstraint unique:table.uniqueConstraints())keys.add("UNIQUE KEY ("+quoted(unique.columnNames())+")");
   for(Index index:table.indexes())keys.add((index.unique()?"UNIQUE KEY ":"KEY ")+(index.name().isEmpty()?"":"`"+index.name()+"` ")+"("+quoted(index.columnList().split(","))+")");
   columns.addAll(keys);System.out.println("CREATE TABLE `"+table.name()+"` (\n  "+String.join(",\n  ",columns)+"\n) ENGINE=InnoDB ROW_FORMAT=DYNAMIC DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;\n");
  }
  System.out.println("INSERT INTO meta_active_release (id,releaseId,version) VALUES ('active',NULL,0);");
 }
 private static String quoted(String[] names){List<String> out=new ArrayList<String>();for(String s:names)out.add("`"+s.trim()+"`");return String.join(",",out);}
}
