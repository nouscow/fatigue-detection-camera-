package com.fatigue.service;

import com.fatigue.db.FaceDataRepository;
import com.fatigue.db.entity.Person;
import org.bytedeco.opencv.opencv_core.Mat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 人脸注册管理器 - 管理人脸注册、识别和未知脸提示
 *
 * <p>
 * 职责：
 * <ul>
 * <li>跟踪未注册的人脸（临时 embedding 缓存）</li>
 * <li>当检测到未知脸时，提示用户命名并注册</li>
 * <li>提供人脸识别查询接口</li>
 * <li>管理已注册人员列表</li>
 * </ul>
 * </p>
 *
 * <p>
 * 【李】这是拓展二的核心管理模块，串联 FaceRecognitionService 和 FaceDetectorService。
 * </p>
 */
public class PersonRegistry {

    private static final Logger logger = LoggerFactory.getLogger(PersonRegistry.class);

    /** 人脸识别服务 */
    private final FaceRecognitionService recognitionService;

    /** 数据访问层 */
    private final FaceDataRepository repository;

    /** 未知脸临时缓存：trackingId → embedding（用于等待用户命名） */
    private final Map<String, float[]> pendingRegistrations = new ConcurrentHashMap<>();

    /** 未知脸临时缓存：trackingId → face crop（用于显示预览） */
    private final Map<String, Mat> pendingFaceCrops = new ConcurrentHashMap<>();

    /** 未知脸计数器（用于生成临时 ID，AtomicInteger保证线程安全） */
    private final java.util.concurrent.atomic.AtomicInteger unknownCounter = new java.util.concurrent.atomic.AtomicInteger(
            0);

    /**
     * 构造函数。
     *
     * @param recognitionService
     *            人脸识别服务
     * @param repository
     *            数据访问层
     */
    public PersonRegistry(FaceRecognitionService recognitionService, FaceDataRepository repository) {
        this.recognitionService = recognitionService;
        this.repository = repository;
    }

    /**
     * 获取人脸识别服务实例（供 UI 层直接调用特征提取等操作）。
     */
    public FaceRecognitionService getRecognitionService() {
        return recognitionService;
    }

    /**
     * 识别人脸：将输入 embedding 与所有已注册的人脸进行比对。
     *
     * @param embedding
     *            待识别的特征向量
     * @return 匹配的人员，未匹配返回 null
     */
    public Person identify(float[] embedding) {
        return recognitionService.identify(embedding);
    }

    /**
     * 注册新人脸：将人脸特征向量与人员关联。
     *
     * @param personId
     *            人员 ID
     * @param embedding
     *            特征向量
     * @return 是否注册成功
     */
    public boolean registerFace(long personId, float[] embedding) {
        return recognitionService.registerFace(personId, embedding);
    }

    /**
     * 为已注册人员添加额外角度的特征向量。
     *
     * <p>
     * 用于多角度注册流程：在初始注册后，引导用户在不同角度
     * （左转、右转、微低头、微仰头）各采集一个 embedding，
     * 提升大角度场景下的识别率。
     * </p>
     *
     * @param personId
     *            人员 ID
     * @param embedding
     *            特征向量
     * @param angleLabel
     *            角度标签（FRONT/LEFT/RIGHT/UP/DOWN）
     * @return 是否注册成功
     */
    public boolean addEmbedding(long personId, float[] embedding, String angleLabel) {
        return recognitionService.registerFace(personId, embedding, angleLabel);
    }

    /**
     * 获取指定人员已注册的特征向量数量。
     *
     * @param personId
     *            人员 ID
     * @return 特征向量数量
     */
    public int getEmbeddingCount(long personId) {
        return recognitionService.getEmbeddingCount(personId);
    }

    /**
     * 记录未注册的人脸（用于后续提示用户命名）。
     *
     * @param trackingId
     *            临时跟踪 ID
     * @param embedding
     *            特征向量
     * @param faceCrop
     *            人脸裁剪图像（可选，用于预览）
     */
    public void trackUnknownFace(String trackingId, float[] embedding, Mat faceCrop) {
        pendingRegistrations.put(trackingId, embedding);
        if (faceCrop != null) {
            pendingFaceCrops.put(trackingId, faceCrop);
        }
        logger.info("记录未知脸: {}", trackingId);
    }

    /**
     * 获取未注册人脸的特征向量。
     *
     * @param trackingId
     *            临时跟踪 ID
     * @return 特征向量，不存在返回 null
     */
    public float[] getPendingEmbedding(String trackingId) {
        return pendingRegistrations.get(trackingId);
    }

    /**
     * 获取未注册人脸的裁剪图像。
     *
     * @param trackingId
     *            临时跟踪 ID
     * @return 人脸裁剪图像，不存在返回 null
     */
    public Mat getPendingFaceCrop(String trackingId) {
        return pendingFaceCrops.get(trackingId);
    }

    /**
     * 完成注册：将未注册的人脸与新创建的人员关联。
     *
     * @param trackingId
     *            临时跟踪 ID
     * @param name
     *            人员姓名
     * @param employeeId
     *            工号（可选）
     * @param department
     *            部门（可选）
     * @return 新创建的人员，失败返回 null
     */
    public Person completeRegistration(String trackingId, String name, String employeeId, String department) {
        float[] embedding = pendingRegistrations.remove(trackingId);
        Mat faceCrop = pendingFaceCrops.remove(trackingId);
        if (faceCrop != null) {
            faceCrop.release();
        }

        if (embedding == null) {
            logger.error("未找到待注册的 embedding: {}", trackingId);
            return null;
        }

        // 创建新人员
        Person person = new Person(name, employeeId, department);
        long personId = repository.insertPerson(person);

        if (personId > 0) {
            person.setId(personId);
            // 注册人脸
            if (recognitionService.registerFace(personId, embedding)) {
                logger.info("人脸注册成功: {} (ID={})", name, personId);
                return person;
            } else {
                logger.error("人脸特征写入失败: {}", name);
                repository.deletePerson(personId);
                return null;
            }
        }

        logger.error("人员创建失败: {}", name);
        return null;
    }

    /**
     * 取消注册（用户放弃命名）。
     *
     * @param trackingId
     *            临时跟踪 ID
     */
    public void cancelRegistration(String trackingId) {
        pendingRegistrations.remove(trackingId);
        Mat faceCrop = pendingFaceCrops.remove(trackingId);
        if (faceCrop != null) {
            faceCrop.release();
        }
        logger.info("取消注册: {}", trackingId);
    }

    /**
     * 获取所有待注册的未识别脸。
     *
     * @return 临时跟踪 ID 列表
     */
    public List<String> getPendingTrackingIds() {
        return new ArrayList<>(pendingRegistrations.keySet());
    }

    /**
     * 获取待注册的未识别脸数量。
     */
    public int getPendingCount() {
        return pendingRegistrations.size();
    }

    /**
     * 生成下一个临时跟踪 ID。
     */
    public String generateTrackingId() {
        return "unknown_" + unknownCounter.incrementAndGet();
    }

    /**
     * 删除人员及其人脸特征。
     *
     * @param personId
     *            人员 ID
     * @return 是否删除成功
     */
    public boolean deletePerson(long personId) {
        recognitionService.removeFace(personId);
        return repository.deletePerson(personId);
    }

    /**
     * 刷新人脸识别缓存。
     */
    public void refreshCache() {
        recognitionService.refreshCache();
    }

    /**
     * 获取已注册的人脸数量。
     */
    public int getRegisteredCount() {
        return recognitionService.getRegisteredCount();
    }

    /**
     * 获取所有已注册的人员。
     */
    public List<Person> getAllRegisteredPersons() {
        return repository.getAllPersonsWithEmbedding();
    }

    /**
     * 设置相似度阈值。
     */
    public void setThreshold(float threshold) {
        recognitionService.setThreshold(threshold);
    }

    /**
     * 获取当前相似度阈值。
     */
    public float getThreshold() {
        return recognitionService.getThreshold();
    }
}
