package com.reuseloop.dao;

import java.sql.*;
import java.time.Instant;
import java.util.*;
import javax.sql.DataSource;
import com.reuseloop.model.Notification;

/** JDBC implementation of notification storage. */
public final class JdbcNotificationDao implements NotificationDao {
    private static final String COLUMNS = "id, user_id, item_id, reservation_id, type, title, body, read_at, created_at";
    private final DataSource dataSource;
    public JdbcNotificationDao(DataSource dataSource) { this.dataSource = Objects.requireNonNull(dataSource); }
    @Override public Notification insert(Connection c, long userId, Long itemId, Long reservationId,
            String type, String title, String body, Instant createdAt) throws SQLException {
        String sql = "INSERT INTO notifications (user_id,item_id,reservation_id,type,title,body,created_at) VALUES (?,?,?,?,?,?,?) RETURNING " + COLUMNS;
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setLong(1,userId); if (itemId == null) s.setNull(2,Types.BIGINT); else s.setLong(2,itemId);
            if (reservationId == null) s.setNull(3,Types.BIGINT); else s.setLong(3,reservationId);
            s.setString(4,type); s.setString(5,title); s.setString(6,body); s.setTimestamp(7,Timestamp.from(createdAt));
            try (ResultSet r=s.executeQuery()) { if (!r.next()) throw new SQLException("Notification insert returned no row"); return map(r); }
        }
    }
    @Override public List<Notification> findByUser(long userId, int limit) {
        String sql="SELECT "+COLUMNS+" FROM notifications WHERE user_id=? ORDER BY created_at DESC,id DESC LIMIT ?";
        try (Connection c=dataSource.getConnection(); PreparedStatement s=c.prepareStatement(sql)) {
            s.setLong(1,userId); s.setInt(2,limit); try(ResultSet r=s.executeQuery()){ List<Notification> all=new ArrayList<>(); while(r.next())all.add(map(r)); return all; }
        } catch(SQLException e){ throw new DataAccessException("Could not load notifications",e); }
    }
    @Override public long countUnread(long userId) { try(Connection c=dataSource.getConnection(); PreparedStatement s=c.prepareStatement("SELECT COUNT(*) FROM notifications WHERE user_id=? AND read_at IS NULL")){s.setLong(1,userId);try(ResultSet r=s.executeQuery()){return r.next()?r.getLong(1):0;}}catch(SQLException e){throw new DataAccessException("Could not count notifications",e);} }
    @Override public boolean markRead(long id,long userId,Instant at){try(Connection c=dataSource.getConnection();PreparedStatement s=c.prepareStatement("UPDATE notifications SET read_at=? WHERE id=? AND user_id=? AND read_at IS NULL")){s.setTimestamp(1,Timestamp.from(at));s.setLong(2,id);s.setLong(3,userId);return s.executeUpdate()==1;}catch(SQLException e){throw new DataAccessException("Could not update notification",e);}}
    private static Notification map(ResultSet r)throws SQLException{return new Notification(r.getLong("id"),r.getLong("user_id"),(Long)r.getObject("item_id"),(Long)r.getObject("reservation_id"),r.getString("type"),r.getString("title"),r.getString("body"),instant(r.getTimestamp("read_at")),instant(r.getTimestamp("created_at")));}
    private static Instant instant(Timestamp t){return t==null?null:t.toInstant();}
}
