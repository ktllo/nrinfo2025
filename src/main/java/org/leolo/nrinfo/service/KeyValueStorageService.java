package org.leolo.nrinfo.service;

import org.leolo.nrinfo.dao.PersistenceDataDao;
import org.leolo.nrinfo.util.CommonUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.*;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;

@Service
public class KeyValueStorageService {

    @Autowired
    private PersistenceDataDao persistenceDataDao;

    public void saveString(String key, String value) {
        try {
            persistenceDataDao.upsertData(key, value.getBytes());
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public String getString(String key) {
        try {
            return new String(persistenceDataDao.getData(key));
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void saveByteArray(String key, byte[] value) {
        try {
            persistenceDataDao.upsertData(key, value);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public byte[] getByteArray(String key) {
        try {
            return persistenceDataDao.getData(key);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public <T> void saveObject(String key, T object) {
        if (!(object instanceof Serializable)) {
            throw new RuntimeException("Object is not serializable");
        } else {
            try (
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    ObjectOutputStream oos = new ObjectOutputStream(bos)
            ) {
                oos.writeObject(object);
                oos.flush();
                persistenceDataDao.upsertData(key, bos.toByteArray());
            } catch (IOException|SQLException e) {
                throw new RuntimeException(e);
            }
        }
    }

    public <T> T getObject(String key) {
        byte [] data = null;
        try {
            data = persistenceDataDao.getData(key);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        if (data == null) {
            return null;
        }
        try (
                ByteArrayInputStream bis = new ByteArrayInputStream(data);
                ObjectInputStream ois = new ObjectInputStream(bis)
        ) {
            Object obj = ois.readObject();
            if (obj == null) {
                return null;
            }
            return (T) obj;

        } catch (IOException | ClassNotFoundException e) {
            throw new RuntimeException(e);
        }
    }

    public void saveLong(String key, long value) {
        try (
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                DataOutputStream oos = new DataOutputStream(bos)
        ) {
            oos.writeLong(value);
            oos.flush();
            persistenceDataDao.upsertData(key, bos.toByteArray());
        } catch (IOException|SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public long getLong(String key) {
        byte [] data = null;
        try {
            data = persistenceDataDao.getData(key);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        if (data == null) {
            return 0;
        }
        try (
                ByteArrayInputStream bis = new ByteArrayInputStream(data);
                DataInputStream ois = new DataInputStream(bis)
        ) {
            return ois.readLong();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void saveDouble(String key, double value) {
        try (
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                DataOutputStream dos = new DataOutputStream(bos)
        ) {
            dos.writeDouble(value);
            persistenceDataDao.upsertData(key, bos.toByteArray());
        } catch (IOException | SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public double getDouble(String key) {
        byte[] data;
        try {
            data = persistenceDataDao.getData(key);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        if (data == null) {
            return 0;
        }

        try (
                ByteArrayInputStream bis = new ByteArrayInputStream(data);
                DataInputStream dis = new DataInputStream(bis)
        ) {
            return dis.readDouble();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }



    public void saveInt(String key, int value) {
        try (
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                DataOutputStream dos = new DataOutputStream(bos)
        ) {
            dos.writeInt(value);
            persistenceDataDao.upsertData(key, bos.toByteArray());
        } catch (IOException | SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public int getInt(String key) {
        byte[] data;
        try {
            data = persistenceDataDao.getData(key);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        if (data == null) {
            return 0;
        }

        try (
                ByteArrayInputStream bis = new ByteArrayInputStream(data);
                DataInputStream dis = new DataInputStream(bis)
        ) {
            return dis.readInt();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }



    public void saveFloat(String key, float value) {
        try (
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                DataOutputStream dos = new DataOutputStream(bos)
        ) {
            dos.writeFloat(value);
            persistenceDataDao.upsertData(key, bos.toByteArray());
        } catch (IOException | SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public float getFloat(String key) {
        byte[] data;
        try {
            data = persistenceDataDao.getData(key);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        if (data == null) {
            return 0;
        }

        try (
                ByteArrayInputStream bis = new ByteArrayInputStream(data);
                DataInputStream dis = new DataInputStream(bis)
        ) {
            return dis.readFloat();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void saveBoolean(String key, boolean value) {
        try (
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                DataOutputStream dos = new DataOutputStream(bos)
        ) {
            dos.writeBoolean(value);
            persistenceDataDao.upsertData(key, bos.toByteArray());
        } catch (IOException | SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean getBoolean(String key) {
        byte[] data;
        try {
            data = persistenceDataDao.getData(key);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        if (data == null) {
            return false;
        }

        try (
                ByteArrayInputStream bis = new ByteArrayInputStream(data);
                DataInputStream dis = new DataInputStream(bis)
        ) {
            return dis.readBoolean();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void saveUUID(String key, UUID value) {
        saveByteArray(key, CommonUtil.uuidToBytes(value));
    }

    public UUID getUUID(String key) {
        byte[] data = getByteArray(key);
        if (data == null) {
            return null;
        }
        if (data.length != 16) {
            throw new RuntimeException("Illegal data length");
        }
        return CommonUtil.bytesToUUID(data);
    }

    public void saveInstant(String key, Instant value) {
        if (value != null) {
            saveLong(key, value.getEpochSecond());
        }
    }

    public Instant getInstant(String key) {
        long epochSecond = getLong(key);
        if (epochSecond == 0) {
            return null;
        }
        return Instant.ofEpochSecond(epochSecond);
    }


}
