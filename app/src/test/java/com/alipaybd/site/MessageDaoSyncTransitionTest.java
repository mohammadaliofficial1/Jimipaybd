package com.alipaybd.site;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.alipaybd.site.data.MessageDao;
import com.alipaybd.site.data.MessageModel;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MessageDaoSyncTransitionTest {

    @Test
    public void markSyncSuccessMovesPendingSmsToCompleted() {
        Context context = ApplicationProvider.getApplicationContext();
        MessageDao dao = new MessageDao(context);

        MessageModel sms = new MessageModel();
        sms.sender = "bkash";
        sms.body = "You have received Tk 500 from 01712345678. TrxID VERIFY999";
        sms.status = MessageModel.STATUS_PENDING;
        sms.method = "bKash";
        sms.isKnownMethod = true;
        sms.trxId = "VERIFY999";
        sms.amount = 500.0;
        sms.source = MessageModel.SOURCE_SMS;
        sms.phone = "01712345678";
        sms.syncStatus = MessageModel.SYNC_NOT_SENT;
        sms.createdAt = System.currentTimeMillis();

        long id = dao.insertSmsIfNotDuplicate(sms);
        assertTrue(id > 0);
        assertEquals(1, dao.getKnownCountByStatus(MessageModel.STATUS_PENDING));
        assertEquals(0, dao.getKnownCountByStatus(MessageModel.STATUS_COMPLETED));

        dao.markSyncSuccess(id);

        MessageModel updated = dao.getById(id);
        assertNotNull(updated);
        assertEquals(MessageModel.STATUS_COMPLETED, updated.status);
        assertEquals(MessageModel.SYNC_SENT, updated.syncStatus);
        assertTrue(updated.completedAt > 0);
        assertEquals(0, dao.getKnownCountByStatus(MessageModel.STATUS_PENDING));
        assertEquals(1, dao.getKnownCountByStatus(MessageModel.STATUS_COMPLETED));
    }
}
