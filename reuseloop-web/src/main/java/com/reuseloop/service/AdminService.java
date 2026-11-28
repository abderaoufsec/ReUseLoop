package com.reuseloop.service;

import java.sql.*;
import java.util.*;
import com.reuseloop.dao.JdbcUserDao;
import com.reuseloop.dao.UserDao;
import com.reuseloop.model.*;
import com.reuseloop.util.Database;

/** Server-side administrative functions. Every caller must be an active admin. */
public final class AdminService {
    private final UserDao users;
    public AdminService(UserDao users) { this.users = Objects.requireNonNull(users); }
    public static AdminService createDefault(){ return new AdminService(new JdbcUserDao(Database.getDataSource())); }
    public List<User> users(String query){ return users.findPage(query,0,100); }
    public Map<String,Long> summary(){
        Map<String,Long> out=new LinkedHashMap<>();
        try(Connection c=Database.getConnection()) {
            Map<String, String> queries = Map.of(
                    "users", "SELECT COUNT(*) FROM users",
                    "items", "SELECT COUNT(*) FROM items",
                    "activeReservations", "SELECT COUNT(*) FROM reservations WHERE status = 'active'",
                    "exchanges", "SELECT COUNT(*) FROM exchange_history");
            for (Map.Entry<String, String> entry : queries.entrySet()) {
                try (Statement s=c.createStatement(); ResultSet r=s.executeQuery(entry.getValue())) {
                    r.next(); out.put(entry.getKey(), r.getLong(1));
                }
            }
            return out;
        }
        catch(SQLException e){throw new com.reuseloop.dao.DataAccessException("Could not load dashboard summary",e);}
    }
    public void updateUser(long id, String role, String status, User actor){
        requireAdmin(actor); if(id<=0) throw new ValidationException("id","Invalid user.");
        User target=users.findById(id).orElseThrow(()->new ValidationException("id","User not found."));
        Role newRole=role==null||role.isBlank()?target.role():Role.fromDatabase(role);
        UserStatus newStatus=status==null||status.isBlank()?target.status():UserStatus.fromDatabase(status);
        if(target.id()==actor.id() && (!newRole.equals(Role.ADMIN)||!newStatus.isActive())) throw new ValidationException("user","You cannot remove your own administrator access.");
        users.updateRole(id,newRole); users.updateStatus(id,newStatus);
    }
    private static void requireAdmin(User u){if(u==null||!u.isAdmin()||!u.status().isActive())throw new AuthorizationException("Administrator access is required.");}
}
