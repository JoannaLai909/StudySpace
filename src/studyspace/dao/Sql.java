package studyspace.dao;
import java.sql.*;
import java.util.*;
final class Sql {
    private Sql() { }
    @FunctionalInterface interface Mapper<T> { T map(ResultSet r) throws SQLException; }
    static PreparedStatement prepare(Connection c,String sql,Object... args) throws SQLException {
        PreparedStatement p=c.prepareStatement(sql);
        try { for(int i=0;i<args.length;i++) p.setObject(i+1,args[i]); return p; }
        catch(SQLException ex) { p.close(); throw ex; }
    }
    static <T> List<T> list(Connection c,String sql,Mapper<T> mapper,Object... args) throws SQLException {
        try(PreparedStatement p=prepare(c,sql,args);ResultSet r=p.executeQuery()) {
            List<T> out=new ArrayList<>(); while(r.next())out.add(mapper.map(r)); return out;
        }
    }
    static int count(Connection c,String sql,Object... args) throws SQLException {
        try(PreparedStatement p=prepare(c,sql,args);ResultSet r=p.executeQuery()){ if(!r.next())throw new SQLException("No count row"); return r.getInt(1); }
    }
    static int update(Connection c,String sql,Object... args) throws SQLException {
        try(PreparedStatement p=prepare(c,sql,args)){return p.executeUpdate();}
    }
    static long insert(Connection c,String sql,Object... args) throws SQLException {
        update(c,sql,args);
        try(Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT last_insert_rowid()")){if(!r.next())throw new SQLException("Missing ID");return r.getLong(1);}
    }
}
