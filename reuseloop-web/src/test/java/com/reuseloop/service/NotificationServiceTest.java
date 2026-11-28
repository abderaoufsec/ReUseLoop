package com.reuseloop.service;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.Connection;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import com.reuseloop.dao.NotificationDao;
import com.reuseloop.model.*;

class NotificationServiceTest {
    private static final User ALICE = new User(1,"alice@example.edu","Alice",Role.STUDENT,UserStatus.ACTIVE,null,Instant.EPOCH);
    @Test void listsCountsAndMarksOnlyTheCurrentUsersNotifications() {
        FakeDao dao=new FakeDao(); dao.items.add(new Notification(5,1,null,null,"test","Title","Body",null,Instant.EPOCH));
        dao.items.add(new Notification(6,2,null,null,"test","Other","Body",null,Instant.EPOCH));
        NotificationService service=new NotificationService(dao,Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"),ZoneOffset.UTC));
        assertEquals(1,service.list(ALICE).size()); assertEquals(1,service.unreadCount(ALICE));
        assertTrue(service.markRead(5,ALICE)); assertEquals(0,service.unreadCount(ALICE));
        assertFalse(service.markRead(6,ALICE));
    }
    private static final class FakeDao implements NotificationDao {
        final List<Notification> items=new ArrayList<>();
        public Notification insert(Connection c,long u,Long i,Long r,String type,String title,String body,Instant at){Notification n=new Notification(items.size()+1,u,i,r,type,title,body,null,at);items.add(n);return n;}
        public List<Notification> findByUser(long u,int limit){return items.stream().filter(n->n.userId()==u).limit(limit).toList();}
        public long countUnread(long u){return items.stream().filter(n->n.userId()==u&&n.isUnread()).count();}
        public boolean markRead(long id,long user,Instant at){for(int x=0;x<items.size();x++){Notification n=items.get(x);if(n.id()==id&&n.userId()==user&&n.isUnread()){items.set(x,new Notification(n.id(),n.userId(),n.itemId(),n.reservationId(),n.type(),n.title(),n.body(),at,n.createdAt()));return true;}}return false;}
    }
}
