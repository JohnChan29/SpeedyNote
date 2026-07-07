#include "thread_pool.h"

ThreadPool::ThreadPool(size_t threadCount) {
    if (threadCount == 0) {
        threadCount = std::max(2u, std::thread::hardware_concurrency());
    }
    for (size_t i = 0; i < threadCount; i++) {
        workers_.emplace_back(&ThreadPool::workerLoop, this);
    }
}

ThreadPool::~ThreadPool() { shutdown(); }

void ThreadPool::workerLoop() {
    while (true) {
        std::function<void()> task;
        {
            std::unique_lock<std::mutex> lock(queueMutex_);
            condition_.wait(lock, [this] { return stop_ || !tasks_.empty(); });
            if (stop_ && tasks_.empty()) return;
            task = std::move(tasks_.front());
            tasks_.pop();
        }
        activeCount_++;
        task();
        activeCount_--;
        completedTasks_++;
        finished_.notify_all();
    }
}

void ThreadPool::waitAll() {
    std::unique_lock<std::mutex> lock(queueMutex_);
    finished_.wait(lock, [this] {
        return tasks_.empty() && activeCount_ == 0;
    });
}

size_t ThreadPool::pendingTasks() const { return tasks_.size(); }
size_t ThreadPool::activeThreads() const { return activeCount_; }

void ThreadPool::resize(size_t newCount) {
    shutdown();
    stop_ = false;
    workers_.clear();
    for (size_t i = 0; i < newCount; i++) {
        workers_.emplace_back(&ThreadPool::workerLoop, this);
    }
}

void ThreadPool::shutdown() {
    {
        std::unique_lock<std::mutex> lock(queueMutex_);
        stop_ = true;
    }
    condition_.notify_all();
    for (auto& w : workers_) {
        if (w.joinable()) w.join();
    }
}
