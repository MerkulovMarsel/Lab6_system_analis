pipeline {
    agent any
    options {
        timestamps()
        disableConcurrentBuilds()
    }
    stages {
        stage('CI: build and test') {
            steps {
                sh 'mvn -q -B package'
            }
        }
        stage('CD: build Docker image') {
            steps {
                sh 'docker build -t learning-platform:latest .'
            }
        }
        stage('CD: deploy (PostgreSQL + app)') {
            steps {
                sh 'docker compose up -d --build'
            }
        }
    }
    post {
        success {
            echo 'SUCCESS: app deployed to http://localhost:8090'
        }
        failure {
            echo 'FAILURE: one of the stages failed, see the console'
        }
    }
}